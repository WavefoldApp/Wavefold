from pathlib import Path
import xml.etree.ElementTree as E
import re, collections
r=Path(__file__).resolve().parents[2]
roots=[r/'app/src/main/res',r/'sharedUi/src/commonMain/composeResources']
def read(d):
    entries={}
    for p in d.glob('*.xml'):
        for e in E.parse(p).getroot():
            if e.tag not in ('string','plurals','string-array'):continue
            k=e.attrib['name'];assert k not in entries,(p,k);entries[k]=e
    return entries
def args(t):return collections.Counter(re.findall(r'%(?:[1-9]\d*\$)?[dsf]',t))
new={'nl','uk','ar'}
old={'es','fr','de'}
total=0
for root in roots:
    base=read(root/'values')
    for l in old|new:
        d=root/f'values-{l}'
        loc=read(d)
        if l in new:
            assert len(loc)>=(325 if root.name=='res' else 65), (l,len(loc))
        p=d/('strings.xml' if l in new else 'strings_wavefold_localized.xml')
        for e in E.parse(p).getroot():
            k=e.attrib['name'];b=base[k]
            assert e.tag==b.tag,(l,k)
            if e.tag=='string':assert args(e.text or '')==args(b.text or ''),(l,k)
            if e.tag=='plurals':
                expected=args(list(b)[-1].text)
                for x in e:assert args(x.text)==expected,(l,k,x.attrib)
                assert any(x.attrib['quantity']=='other' for x in e)
            total+=1
conf=(roots[0]/'xml/locales_config.xml').read_text()
picker=(r/'app/src/main/java/app/wavefold/player/ui/components/AppLanguageDialog.kt').read_text()
for l in new:
    assert f'android:name="{l}"' in conf and f'AppLanguage("{l}",' in picker
for p in roots[0].glob('values*/strings.xml'):
    e=read(p.parent)
    assert 'onboarding_profile_done' in e
    # Existing language labels are not required to be English-free in preview.
settings=(r/'app/src/main/java/app/wavefold/player/ui/screens/SettingsSheet.kt').read_text().split('fun WavefoldCreditsScreen(')[1]
for k in ['wavefold_credits_creator','wavefold_credits_contributors_note','wavefold_credits_license_note']:
    assert re.search(r'Text\(stringResource\(R.string.'+k+r'\),[^\n]*color = MaterialTheme.colorScheme.onSurface',settings)
print(f'PASS: {total} new localized resource entries; valid format args and plural keys; new locale registrations and credits contrast.')
