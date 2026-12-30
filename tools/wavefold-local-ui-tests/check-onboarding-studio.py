"""Keep first-run setup local, optional and consistent with the profile and Library."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET

root=Path(__file__).resolve().parents[2]
source=root/'app/src/main/java/app/wavefold/player/ui/onboarding'
screen=(source/'OnboardingScreen.kt').read_text()
components=(source/'OnboardingComponents.kt').read_text()
assert 'LocalProfileMediaEditor(Modifier.fillMaxWidth(), onSavingChanged = onSavingChanged)' in screen
assert 'R.drawable.wavefold_local_music_cover' in components
assert 'onboarding_step_count, step, 3' in components
assert components.index('onboarding_step_count, step, 3') < components.index('(1..3).forEach')
assert 'if (firstPage) {\n            Spacer' in components
assert 'OnboardingBrandArtwork()' in screen and 'stringResource(R.string.onboarding_title)' not in screen
assert 'MeshGradientBackground' not in screen and 'cyclingMeshPalette' not in screen
assert 'AppSettings.reduceAnimation' in screen
assert 'ActivityResultContracts.OpenDocumentTree()' in screen
assert 'takePersistableUriPermission' in screen
assert 'onboarding_music_folder_later' in screen and 'if (chosen.isEmpty()) return@next' in screen
assert 'onboarding_profile_skip' not in screen
files=list((root/'app/src/main/res').glob('values*/strings_onboarding.xml'))
assert len(files)==25
keys={'welcome_title','welcome_hint','profile_heading','library_heading','optional_step','step_count','local_privacy'}
for p in files:
    items={el.attrib['name']:el.text for el in ET.parse(p).getroot().findall('string')}
    assert set(items)=={'onboarding_'+k for k in keys}, p
    assert all(items.values())
    assert sorted(re.findall(r'%\d+\$d',items['onboarding_step_count']))==['%1$d','%2$d'],p
print('PASS: local onboarding, real profile editor, Library cover, accessible steps, 25 locales.')
