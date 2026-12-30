package app.wavefold.player.data
fun main() {
 val id=LocalGroups.artistPageId("local:all","Artist: A")
 val same=LocalGroups.artistPageId("local:downloads","ARTIST: A")
 check(LocalGroups.artistArtworkKey(id)=="artist: a")
 check(LocalGroups.artistArtworkKey(same)==LocalGroups.artistArtworkKey(id))
 check(LocalGroups.artistArtworkKey(LocalGroups.artistPageId("local:all","Artist: B"))!="artist: a")
 check(LocalGroups.artistArtworkKey(LocalGroups.albumPageId("local:all","Artist: A"))==null)
 check(LocalGroups.artistArtworkKey("UC1234")==null)
 check(LocalGroups.artistArtworkKey("local:group:artist:all:   ")==null)
 check(LocalGroups.artistArtworkKey(null)==null)
 check(LocalGroups.artistArtworkKey(LocalGroups.artistPageId("local:all","Ártist"))!="artist")
 println("PASS: 8 local artist identity cases, independent of folder and isolated from albums and online artists.")
}
