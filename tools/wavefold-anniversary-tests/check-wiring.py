from pathlib import Path
from zipfile import ZipFile
import re
import xml.etree.ElementTree as ET

root=Path(".")
res=root/"app/src/main/res"
source=root/"app/src/main/java/app/wavefold/player"
manifest=ET.parse(root/"app/src/main/AndroidManifest.xml").getroot()
ns="{http://schemas.android.com/apk/res/android}"
aliases=[a for a in manifest.findall("./application/activity-alias") if "LauncherAnniversary" in a.get(ns+"name","")]
assert len(aliases)==49
assert all(a.get(ns+"enabled")=="false" and a.get(ns+"targetActivity")==".LauncherEntryActivity" for a in aliases)
assert len({a.get(ns+"icon") for a in aliases})==49
for alias in aliases:
    name=alias.get(ns+"icon").split("/")[1]
    ET.parse(res/"mipmap-anydpi"/f"{name}.xml")
    foreground=ET.parse(res/"drawable"/f"{name}_foreground.xml")
    if name.endswith("_13"):
        assert foreground.getroot().tag=="shape"
        assert (res/"drawable-nodpi"/f"{name}_art.webp").is_file()
    else:
        groups=foreground.findall("group")
        assert len(groups)==1 and groups[0].find("path").get(ns+"fillType")=="evenOdd"
        assert len(groups[0].find("path").get(ns+"pathData"))>7000
    ET.parse(res/"drawable"/f"{name}_background.xml")
keys={"anniversary_title","anniversary_year","anniversary_message","anniversary_today_only","anniversary_theme","anniversary_revert_theme","anniversary_icon","anniversary_icon_active","anniversary_continue","anniversary_celebrations","anniversary_use_both"}
strings=list(res.glob("values*/strings.xml"))
assert len(strings)==25
for file in strings:
    tree=ET.parse(file)
    texts={e.get("name"):e.text for e in tree.findall("string")}
    assert keys<=set(texts),file
    assert "%1$d" in texts["anniversary_year"],file
store=(source/"data/profile/MembershipAnniversaryStore.kt").read_text()
assert "selectAnniversaryIcon" in store and "reconcileLauncher" in store
assert "OneTimeWorkRequestBuilder" in store and "next.atStartOfDay(zone)" in store
assert "Period" not in store.split("scheduleExpiration(context: Context, fromWorker: Boolean)")[1]
assert "selectNormalIcon" in store and 'putString(NORMAL_ICON, normal.name)' in store
activity=(source/"MainActivity.kt").read_text()
assert "registerCreation(context)" in activity
assert "MembershipAnniversaryObserver(accountReady)" in activity
assert "celebrationAccent" not in activity and "artworkColors =" not in activity
assert "MembershipAnniversaryConfetti(" in activity
assert "selectedTab==TAB_HOME && route==null && detail==null" in activity
assert "MembershipAnniversaryScreen(anniversary)" not in activity
ui=(source/"ui/screens/MembershipAnniversaryScreen.kt").read_text()
assert "Intent.ACTION_DATE_CHANGED" in ui and "Intent.ACTION_TIMEZONE_CHANGED" in ui
assert "Lifecycle.Event.ON_RESUME" in ui and "anniversary_use_both" not in ui
settings=(source/"ui/screens/SettingsSheet.kt").read_text()
assert "it.anniversaryYear == null || it==offeredBirthday" in settings
assert "anniversaryEdition" in settings and "anniversaryEdition" in store
backup=(source/"data/backup/FullLocalBackup.kt").read_text()
assert "membership.snapshot(context)" in backup and "membership.restore(context, values, rollback)" in backup
assert "membership.validate(doc.profile)" in backup
assert "restoreProfile(context,old.profile, rollback=true)" in backup
assert "PersonalAnniversaryMark" in ui and "ensureSeed" in store
assert "List(32)" in ui and "tween(2300" in ui and "celebrateHome(context,year)" in ui
assert "value.pendingYear!=year" in store and "value.dismiss(year)" in store
print("Anniversary wiring, 49 distinct disabled launcher aliases, and 25 locale resource sets validated")

# Compose painterResource only supports vector XML and direct raster images. The four seasonal
# assets must point directly to WebP, not Android BitmapDrawable XML, on cold start.
for season in ("christmas","new_year","easter","halloween"):
    stem=f"ic_wf_season_{season}_internal"
    assert f"R.drawable.{stem}_art" in store
    assert (res/"drawable-nodpi"/f"{stem}_art.webp").is_file()
    assert not (res/"drawable"/f"{stem}.xml").exists()
print("PASS: all four seasonal in-app painters use direct raster assets; Recap asset retired.")

# The old component remains accessible after upgrading while Recap is selected,
# but it has the standard icon and cannot be chosen or become a seasonal mark.
legacy = next(a for a in manifest.findall("./application/activity-alias") if a.get(ns+"name") == "${legacyWavefoldComponentPrefix}.LauncherSeasonRecap")
assert legacy.get(ns+"enabled") == "false"
assert legacy.get(ns+"icon") == "@mipmap/ic_launcher" and legacy.get(ns+"roundIcon") == "@mipmap/ic_launcher"
assert "SeasonalCelebration.RECAP" not in store and "AppIcon.SeasonRecap" not in store
assert not list(res.rglob("*season_recap*"))
assert "recapYear(day: LocalDate)" in (source/"data/profile/SeasonalCelebration.kt").read_text()
assert 'fun reconcileLauncher(context: Context)' in store and '&& !it.isSeasonal' in store
print("PASS: Recap launcher art retired; legacy migration alias kept, local Recap availability unchanged.")

# Badge is an interactive, localized duration popup; keep the visual mark unadorned.
mark = (root/'app/src/main/java/app/wavefold/player/ui/screens/MembershipBadgeMark.kt').read_text()
assert 'formatMeasures' in mark and 'PlayerDrawer(' in mark and 'badge.progress' in mark and 'badge.unlocked' in mark
assert 'badge.age.days' in mark and 'membership_locked' in mark
profile=(source/'ui/screens/LocalUserProfileScreen.kt').read_text()
assert 'onClick = onOpenMembershipBadges' in profile and 'MembershipBadgeDrawer(' not in profile
assert 'showMembershipBadges = true' in activity and 'MembershipBadgeDrawer(it, hazeState' in activity
assert activity.index('MembershipBadgeDrawer(it, hazeState') > activity.index('AdaptiveNavBar(')
assert 'keepHeaderVisible=true' in mark
drawer=(root/'sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui/player/PlayerDrawer.kt').read_text()
assert 'if (keepHeaderVisible)' in drawer and '.weight(1f, fill = false).verticalScroll' in drawer
membership_files=list(res.glob('values*/strings_wavefold_membership.xml'))
assert len(membership_files)==25
required={'membership_'+x for x in 'ruby topaz citrine emerald turquoise sapphire amethyst rose_quartz opal prism prism_number starter'.split()}
for f in membership_files:
    strings={s.get('name'):s.text for s in ET.parse(f).getroot()}
    assert required.issubset(strings) and '%1$d' in strings['membership_prism_number'],f
print('PASS: root drawer above navigation, sticky handle, all 25 localized gemstone name sets.')

# Every mutable launcher alias is isolated from the stable player task.
launchers = [a for a in manifest.findall("./application/activity-alias")
             if ".Launcher" in a.get(ns+"name", "")]
assert len(launchers) == 122
assert all(a.get(ns+"targetActivity") == ".LauncherEntryActivity" for a in launchers)
assert sum(a.get(ns+"enabled") == "true" for a in launchers) == 1
assert len({a.get(ns+"name") for a in launchers}) == len(launchers)
entry = next(a for a in manifest.findall("./application/activity")
             if a.get(ns+"name") == ".LauncherEntryActivity")
assert entry.get(ns+"taskAffinity") == "" and entry.get(ns+"noHistory") == "true"
assert entry.get(ns+"excludeFromRecents") == "true"
assert entry.get(ns+"exported") == "false"
entry_source = (source/"LauncherEntryActivity.kt").read_text()
assert "MainActivity::class.java" in entry_source and "FLAG_ACTIVITY_NEW_TASK" in entry_source
assert "finish()" in entry_source and "ACTION_MY_PACKAGE_REPLACED" in entry_source
assert "SafeLauncherIconWorker" in store and "ExistingWorkPolicy.KEEP" in store
refresh = store.split("fun refresh(")[1].split("fun celebrateHome(")[0]
assert "AppIcon.applyTemporary" not in refresh
assert "isMusicActive" in store and "Lifecycle.State.STARTED" in store
assert "AppIcon.isOnlyActive" in refresh and "enqueueLauncherUpdate" in refresh
print("PASS: stable player task, deferred launcher writes, safe upgrade recovery.")
