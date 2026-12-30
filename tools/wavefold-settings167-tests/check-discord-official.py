from pathlib import Path
import xml.etree.ElementTree as ET
r=Path(__file__).resolve().parents[2]
app=r/'app/src/main'
src=app/'java/app/wavefold/player'
service=(src/'playback/PlaybackService.kt').read_text()
settings=(src/'data/settings/AppSettings.kt').read_text()
screen=(src/'ui/screens/DiscordScreen.kt').read_text().split('fun DiscordScreen(',1)[1].split('/** Who this posts as.',1)[0]
presence=(src/'data/discord/WavefoldDiscordPresence.kt').read_text()
native=(app/'cpp/jni/discord_presence_jni.cpp').read_text()
gradle=(r/'app/build.gradle.kts').read_text()
assert 'val legacyDiscordEnabled = false' in settings
assert 'val discordOfficialPresenceEnabled = MutableStateFlow(false)' in settings
assert 'prefs.getBoolean(KEY_DISCORD_OFFICIAL_PRESENCE, false)' in settings
assert 'WavefoldDiscordPresence.publish(payload)' in service and 'DiscordRPC(this@PlaybackService, token)' not in service
assert 'isLocalPlayback(item.mediaId, item)' in service
assert 'WavefoldDiscordPresence.clear()' in service
assert 'KizzyRPC' not in screen and 'discordToken' not in screen and 'button1Visible = false' in screen
assert 'DiscordSocialSdkInit' in presence and '1586547468240425088' in native
assert 'ActivityTypes::Listening' in native and 'ClearRichPresence' in native and 'RunCallbacks' in native
assert 'https://github.com/WavefoldApp/Wavefold' in native
assert 'wavefold.discordSdkPath' in gradle and 'WAVEFOLD_DISCORD_SDK' in gradle
assert 'License-Notices.txt' in gradle
manifest=ET.parse(app/'AndroidManifest.xml').getroot()
a='{http://schemas.android.com/apk/res/android}'; t='{http://schemas.android.com/tools}'
for perm in ('android.permission.RECORD_AUDIO','android.permission.FOREGROUND_SERVICE_MICROPHONE'):
    assert any(e.attrib.get(a+'name')==perm and e.attrib.get(t+'node')=='remove' for e in manifest.findall('uses-permission'))
assert not list(r.rglob('discord_partner_sdk.aar'))
locales=list((app/'res').glob('values*/strings_wavefold_discord_official.xml'))
assert len(locales)==25
assert all(len(ET.parse(f).getroot())==5 for f in locales)
print('PASS: token-free opt-in presence, local metadata only, SDK optional and excluded from Git, 25 translations, no microphone permission')
