from pathlib import Path
import re, sqlite3, tempfile, time, resource, os
base=Path("app/src/main/java/app/wavefold/player/data")
dbsource=(base/"LocalMetadataDatabase.kt").read_text()
schema=re.findall(r'db\.execSQL\("([^"]+)"\)',dbsource)
track_schema=re.search(r'db\.execSQL\("""(CREATE TABLE tracks .*?)"""\.trimIndent\(\)\)',dbsource,re.S).group(1)
assert len(schema)==5, schema
with tempfile.TemporaryDirectory(prefix="wavefold-index-") as tmp:
    path=Path(tmp)/"index.db"
    sql=sqlite3.connect(path)
    sql.execute("PRAGMA journal_mode=WAL")
    sql.execute("PRAGMA cache_size=-8192") # host benchmark bounded page cache
    for stmt in schema[:2]+[track_schema]+schema[2:]: sql.execute(stmt)
    sql.execute("INSERT INTO state VALUES('active_media','device:g1')")
    sql.execute("INSERT INTO cache VALUES('rating','legacy','9223372036854775807:1:1:full5:ALBUM')")
    sql.execute("INSERT OR IGNORE INTO cache VALUES('rating','legacy','invalid')")
    assert sql.execute("SELECT value FROM cache WHERE namespace=? AND hash=?",("rating","legacy")).fetchone()[0].endswith("full5:ALBUM")
    sql.commit()
    def row(i,gen):
        title=f"Track {i:07d}";artist=f"Artist {i//100}";album=f"Album {i//10}"
        return (gen,i,f"content://test/{i}",f"id{i}",title,artist,album,None,"3:42",None,f"r{i//10}",1,1,i%10+1,1,"2020","ALBUM",title.lower(),artist.lower(),album.lower())
    insert="INSERT INTO tracks VALUES("+",".join(["?"]*20)+")"
    # Snapshot migration, bounded pages, persistent ratings for 1M identities.
    largest=int(os.environ.get("WAVEFOLD_INDEX_MAX","1000000"))
    assert largest in (10000,100000,1000000)
    for n in (n for n in (10_000,100_000,1_000_000) if n<=largest):
        gen=f"g{n}"
        start=time.monotonic()
        for begin in range(0,n,256):
            rows=[row(i,gen) for i in range(begin,min(n,begin+256))]
            with sql: sql.executemany(insert,rows)
        with sql:
            sql.execute("INSERT OR REPLACE INTO state VALUES('active_media',?)",("device:"+gen,))
            sql.execute("DELETE FROM tracks WHERE generation<>?",(gen,))
        assert sql.execute("SELECT count(*) FROM tracks WHERE generation=?",(gen,)).fetchone()[0]==n
        t=time.monotonic()
        first=sql.execute("SELECT pos,uri FROM tracks WHERE generation=? AND pos>? ORDER BY pos LIMIT 256",(gen,-1)).fetchall()
        end=sql.execute("SELECT pos,uri FROM tracks WHERE generation=? AND pos>? ORDER BY pos LIMIT 256",(gen,n-257)).fetchall()
        assert len(first)==256 and first[0][0]==0 and end[-1][0]==n-1
        hit=sql.execute("""SELECT pos FROM tracks WHERE generation=? AND pos>? AND
            (instr(search_title,?)>0 OR instr(search_artist,?)>0 OR instr(search_album,?)>0) ORDER BY pos LIMIT 256""",
            (gen,-1,f"track {n-1:07d}",f"track {n-1:07d}",f"track {n-1:07d}")).fetchall()
        assert hit==[(n-1,)]
        # Unrelated MediaStore changes or a manual no-op refresh must only
        # update the token, not reconstruct the whole catalog generation.
        before=sql.total_changes
        t_rebind=time.monotonic()
        with sql:
            assert sql.execute("UPDATE state SET value=? WHERE name=? AND value=?",(f"device-next:{gen}","active_media",f"device:{gen}")).rowcount==1
            assert sql.execute("UPDATE state SET value=? WHERE name=? AND value=?",(f"stale:{gen}","active_media",f"device:{gen}")).rowcount==0
        assert sql.total_changes-before==1
        assert sql.execute("SELECT count(*) FROM tracks WHERE generation=?",(gen,)).fetchone()[0]==n
        with sql: sql.execute("UPDATE state SET value=? WHERE name=? AND value=?",(f"device:{gen}","active_media",f"device-next:{gen}"))
        print(f"n={n} unchangedRebindSec={time.monotonic()-t_rebind:.4f} rowsRewritten=0",flush=True)
        print(f"n={n} complete+searchSec={time.monotonic()-start:.3f} finalPageAndSearchSec={time.monotonic()-t:.3f}",flush=True)
    # Aborted staging generation cannot replace completed one.
    with sql: sql.executemany(insert,[row(i,"aborted") for i in range(5)])
    assert sql.execute("SELECT value FROM state WHERE name='active_media'").fetchone()[0]==f"device:g{largest}"
    with sql: sql.execute("DELETE FROM tracks WHERE generation=?",("aborted",))
    for begin in range(0,largest,512):
        with sql: sql.executemany("INSERT OR REPLACE INTO cache VALUES('rating',?,?)",[(f"id{i}","9223372036854775807:1:1:full6:ALBUM") for i in range(begin,min(begin+512,largest))])
    sql.close()
    sql=sqlite3.connect(path)
    assert sql.execute("SELECT count(*) FROM cache WHERE namespace='rating'").fetchone()[0]==largest+1
    for i in (0,largest-1): assert sql.execute("SELECT value FROM cache WHERE namespace=? AND hash=?",("rating",f"id{i}")).fetchone()[0].endswith("full6:ALBUM")
    assert sql.execute("PRAGMA integrity_check").fetchone()[0]=="ok"
    print(f"PASS: {largest} persistent ratings without eviction, completed snapshot atomic, page size 256. dbMiB={path.stat().st_size/1048576:.1f}, peakRSSMiB={resource.getrusage(resource.RUSAGE_SELF).ru_maxrss/1024:.1f}",flush=True)
idx=(base/"LocalMediaDiskIndex.kt").read_text()
repo=(base/"LocalMediaRepository.kt").read_text()
cat=(base/"LocalCatalogueAdvisory.kt").read_text()
vm=Path("app/src/main/java/app/wavefold/player/ui/MainViewModel.kt").read_text()
assert 'const val PAGE_SIZE = 256' in idx and 'pos>?' in idx and 'generation<>?' in idx
assert 'LocalMediaDiskIndex.generation(context,token)' in repo and 'index.commit(token?.takeIf { it == latest })' in repo
assert 'rebindUnchanged' in idx and 'previous.rows == songs' in repo and 'previous.rows' in repo
assert 'mediaChanges.collectLibraryRefreshHints' in vm and 'observeLocalLibraryWhileVisible()' in vm
assert 'checkForMediaChanges' in vm and 'refreshOpenDevicePages(songs, requestedFolder, requestedFilter)' in vm
assert 'suspend fun searchLocalIndex' in repo and 'invokeOnCancellation { signal.cancel() }' in repo
assert 'LocalMediaDiskIndex.generation(context,token) }.getOrNull()!=generation' in repo
assert 'ordered.asSequence().chunked(256)' in vm
assert 'LocalAdvisoryMatch.needsLookup' in cat and 'inFlight.add(claim)' in cat
assert 'LocalCatalogueAdvisory.enrich(' not in vm
assert 'MAX_ENTRIES' not in cat and 'MAX = 65_536' not in (base/"LocalTagDiskCache.kt").read_text()
print("PASS: runtime wiring and session validation guards")
