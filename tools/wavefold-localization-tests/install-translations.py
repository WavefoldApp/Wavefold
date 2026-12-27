from pathlib import Path
import re, xml.etree.ElementTree as ET
from xml.sax.saxutils import escape
ROOT=Path(__file__).resolve().parents[2]
HERE=Path(__file__).parent
APP=ROOT/'app/src/main/res'; SHARED=ROOT/'sharedUi/src/commonMain/composeResources'
OLD=['es','fr','de']; NEW=['nl','uk','ar']
def catalog(d):
    result={}
    for f in sorted(d.glob('*.xml')):
        for e in ET.parse(f).getroot():
            if e.tag in ('string','plurals','string-array'):
                k=e.attrib['name']; assert k not in result,(f,k); result[k]=e
    return result
def table(path, langs):
    out={l:{} for l in langs}
    for line in path.read_text().splitlines():
        if not line or line.startswith('#'):continue
        k,*v=line.split('|'); assert len(v)==len(langs),(k,len(v))
        for l,t in zip(langs,v):
            assert k not in out[l] and t
            out[l][k]=t
    return out
def args(s):return sorted(re.findall(r'%(?:[1-9]\d*\$)?[dsf]',s))
def android_escape(s):return escape(s.replace("'", "\\'").replace('"','\\"'))
features=table(HERE/'feature-translations.tsv', OLD+NEW)
core=table(HERE/'core-translations.tsv',NEW)
# Correct stale onboarding claims in every existing language.
intro={
'en':('This is your local profile name. You can change it later.','Sign in to access your YouTube Music library, playlists and mixes. Local music works offline without an account.'),
'pt':('Esse é o nome do seu perfil local. Você pode alterá-lo depois.','Entre para acessar sua biblioteca, playlists e mixes do YouTube Music. As músicas locais funcionam offline, sem conta.'),
'es':('Este es el nombre de tu perfil local. Puedes cambiarlo más tarde.','Inicia sesión para acceder a tu biblioteca, listas y mixes de YouTube Music. La música local funciona sin conexión ni cuenta.'),
'fr':('C’est le nom de votre profil local. Vous pourrez le modifier plus tard.','Connectez-vous pour accéder à votre bibliothèque, vos playlists et mixes YouTube Music. La musique locale fonctionne hors ligne, sans compte.'),
'de':('Das ist dein lokaler Profilname. Du kannst ihn später ändern.','Melde dich an, um auf deine YouTube Music-Mediathek, Playlists und Mixe zuzugreifen. Lokale Musik funktioniert offline ohne Konto.'),
'it':('Questo è il nome del tuo profilo locale. Potrai cambiarlo in seguito.','Accedi alla libreria, alle playlist e ai mix di YouTube Music. La musica locale funziona offline, senza account.'),
'pl':('To nazwa Twojego lokalnego profilu. Możesz ją później zmienić.','Zaloguj się, aby mieć dostęp do biblioteki, playlist i miksów YouTube Music. Muzyka lokalna działa offline bez konta.'),
'ru':('Это имя вашего локального профиля. Его можно изменить позже.','Войдите, чтобы открыть медиатеку, плейлисты и миксы YouTube Music. Локальная музыка работает офлайн без аккаунта.'),
'ja':('ローカルプロフィールの名前です。後から変更できます。','ログインすると YouTube Music のライブラリ、プレイリスト、ミックスを利用できます。端末の音楽はアカウントなしでオフライン再生できます。'),
'ko':('로컬 프로필 이름입니다. 나중에 변경할 수 있습니다.','로그인하면 YouTube Music 라이브러리, 재생목록, 믹스를 이용할 수 있습니다. 로컬 음악은 계정 없이 오프라인으로 재생됩니다.'),
'zh':('这是本地个人资料的名称，之后可以更改。','登录后可访问 YouTube Music 音乐库、播放列表和合辑。本地音乐无需账号，即可离线播放。'),
'zh-rTW':('這是本機個人資料的名稱，之後可以更改。','登入後可存取 YouTube Music 音樂庫、播放清單及合輯。本機音樂無須帳戶即可離線播放。'),
'id':('Ini nama profil lokal Anda. Anda dapat mengubahnya nanti.','Masuk untuk mengakses pustaka, playlist, dan mix YouTube Music. Musik lokal dapat diputar secara offline tanpa akun.'),
'hi':('यह आपके स्थानीय प्रोफ़ाइल का नाम है। इसे बाद में बदल सकते हैं।','YouTube Music लाइब्रेरी, प्लेलिस्ट और मिक्स खोलने के लिए साइन इन करें। स्थानीय संगीत बिना खाते के ऑफ़लाइन चलता है।'),
'he':('זה שם הפרופיל המקומי שלך. אפשר לשנות אותו בהמשך.','כדי לגשת לספרייה, לפלייליסטים ולמיקסים של YouTube Music, יש להתחבר. מוזיקה מקומית מתנגנת ללא חיבור וללא חשבון.'),
'fa':('این نام نمایهٔ محلی شماست. بعداً می‌توانید آن را تغییر دهید.','برای دسترسی به کتابخانه، فهرست‌ها و میکس‌های YouTube Music وارد شوید. موسیقی محلی بدون اینترنت و حساب پخش می‌شود.'),
'tr':('Bu yerel profil adınızdır. Daha sonra değiştirebilirsiniz.','YouTube Music kitaplığı, çalma listeleri ve miksler için oturum açın. Yerel müzik hesap olmadan çevrimdışı çalışır.'),
'th':('นี่คือชื่อโปรไฟล์ในเครื่องของคุณ เปลี่ยนได้ในภายหลัง','ลงชื่อเข้าใช้เพื่อเข้าถึงคลัง เพลย์ลิสต์ และมิกซ์ YouTube Music เพลงในเครื่องเล่นแบบออฟไลน์ได้โดยไม่ต้องมีบัญชี'),
'vi':('Đây là tên hồ sơ trên thiết bị. Bạn có thể đổi sau.','Đăng nhập để truy cập thư viện, danh sách phát và bản phối YouTube Music. Nhạc trên thiết bị phát ngoại tuyến mà không cần tài khoản.'),
'sv':('Det här är ditt lokala profilnamn. Du kan ändra det senare.','Logga in för att komma åt bibliotek, spellistor och mixar i YouTube Music. Lokal musik fungerar offline utan konto.'),
'nl':('Dit is je lokale profielnaam. Je kunt die later wijzigen.','Meld je aan voor je YouTube Music-bibliotheek, afspeellijsten en mixes. Lokale muziek werkt offline zonder account.'),
'uk':('Це ім’я вашого локального профілю. Його можна змінити пізніше.','Увійдіть, щоб отримати доступ до медіатеки, списків і міксів YouTube Music. Локальна музика працює офлайн без облікового запису.'),
'ar':('هذا اسم ملفك الشخصي المحلي. يمكنك تغييره لاحقًا.','سجّل الدخول للوصول إلى مكتبة YouTube Music وقوائم التشغيل والمزيجات. تعمل الموسيقى المحلية دون إنترنت أو حساب.')
}
intro['zh-rHK']=intro['b+zh+Hant']=intro['zh-rTW']
for lang, pair in intro.items():
    if lang in NEW:
        core[lang]['onboarding_name_footer'],core[lang]['onboarding_connect_body']=pair
        continue
    p=APP/('values' if lang=='en' else f'values-{lang}')/'strings.xml'
    s=p.read_text()
    for k,v in zip(('onboarding_name_footer','onboarding_connect_body'),pair):
        s,n=re.subn(r'(<string name="'+k+r'">).*?(</string>)',lambda m:m[1]+android_escape(v)+m[2],s,flags=re.S)
        assert n==1,(lang,k)
    p.write_text(s)
# No private relay is offered in Settings any more.
for loc,v in [('values','Connections and network'),('values-pt','Conexões e rede')]:
    p=APP/loc/'strings_settings_preview.xml'
    s=p.read_text(); p.write_text(re.sub(r'(<string name="settings_block_network_access">).*?(</string>)',lambda m:m[1]+v+m[2],s))
# Polish key PT copy.
pt=APP/'values-pt'/'strings_settings_preview.xml'
s=pt.read_text().replace('Conteúdo da Home','Conteúdo do início').replace('Miniaturas e visual de artistas','Capas e imagens de artistas').replace('Tratamento de áudio','Processamento de áudio');pt.write_text(s)
p=APP/'values-pt'/'strings_wavefold_library_organization.xml';s=p.read_text().replace('Mova playlists para cá pelo menu delas.','Use o menu de uma playlist para movê-la para cá.').replace('Salva neste dispositivo','Salvo neste dispositivo');p.write_text(s)
# New language autonyms with clear partial-translation label.
names={'language_dutch_preview':'Nederlands (preview)','language_ukrainian_preview':'Українська (попередня версія)','language_arabic_preview':'العربية (معاينة)'}
def write_xml(p,data,plural=None):
    p.parent.mkdir(parents=True,exist_ok=True)
    rows=['<?xml version="1.0" encoding="utf-8"?>','<resources>']
    rows += [f'    <string name="{k}">{android_escape(v)}</string>' for k,v in sorted(data.items())]
    for k,variants in sorted((plural or {}).items()):
        rows += [f'    <plurals name="{k}">']+[f'        <item quantity="{q}">{android_escape(v)}</item>' for q,v in variants.items()]+['    </plurals>']
    rows += ['</resources>'];p.write_text('\n'.join(rows)+'\n')
write_xml(APP/'values'/'strings_language_previews.xml',names)
# The base resource can contain an app and shared copy; generate both where applicable.
counts={}
for root in (APP,SHARED):
    base=catalog(root/'values')
    for l in OLD+NEW:
        d=root/f'values-{l}'
        # exclude generated file for idempotence.
        old=d/('strings.xml' if l in NEW else 'strings_wavefold_localized.xml')
        if old.exists():old.unlink()
        existing=catalog(d)
        data={**features[l],**core.get(l,{})}
        data={k:v for k,v in data.items() if k in base and k not in existing}
        for k,v in data.items():
            assert base[k].tag=='string',(root,l,k)
            assert args(v)==args(''.join(base[k].itertext())),(root,l,k,v,base[k].text)
        plurals={}
        if root==APP:
            if l in OLD:
                plural={'es':{'one':'%d lista','other':'%d listas'},'fr':{'one':'%d playlist','other':'%d playlists'},'de':{'one':'%d Playlist','other':'%d Playlists'}}[l]
                if 'wavefold_playlist_count' not in existing:plurals['wavefold_playlist_count']=plural
            else:
                labels={
                  'nl':{'wavefold_playlist_count':('%d','afspeellijst','afspeellijsten'),'song_count_plural':('%1$d','nummer','nummers'),'track_count_plural':('%1$d','nummer','nummers'),'artist_count':('%1$d','artiest','artiesten'),'album_count':('%1$d','album','albums')},
                  'uk':{'wavefold_playlist_count':('%d','список','списки','списків'),'song_count_plural':('%1$d','композиція','композиції','композицій'),'track_count_plural':('%1$d','трек','треки','треків'),'artist_count':('%1$d','виконавець','виконавці','виконавців'),'album_count':('%1$d','альбом','альбоми','альбомів')},
                  'ar':{'wavefold_playlist_count':('%d','قائمة تشغيل','قوائم تشغيل'),'song_count_plural':('%1$d','أغنية','أغانٍ'),'track_count_plural':('%1$d','مقطع','مقاطع'),'artist_count':('%1$d','فنان','فنانين'),'album_count':('%1$d','ألبوم','ألبومات')},
                }[l]
                for k,vals in labels.items():
                    if k not in base or k in existing:continue
                    fmt,*forms=vals
                    if l=='uk':variants={'one':forms[0],'few':forms[1],'many':forms[2],'other':forms[2]}
                    elif l=='ar':variants={q:forms[1] if q in ('few','zero') else forms[0] for q in ['zero','one','two','few','many','other']}
                    else:variants={'one':forms[0],'other':forms[1]}
                    plurals[k]={q:(f'{dict(wavefold_playlist_count="عدد قوائم التشغيل",song_count_plural="عدد الأغاني",track_count_plural="عدد المقاطع",artist_count="عدد الفنانين",album_count="عدد الألبومات")[k]}: {fmt}' if l=='ar' else f'{fmt} {v}') for q,v in variants.items()}
        # Use normal base filename for new locales; separate overlay for established ones.
        out=d/('strings.xml' if l in NEW else 'strings_wavefold_localized.xml')
        if l in NEW and out.exists():
            # New locale files are entirely generated by this script.
            # Include all translated keys even on rerun.
            data={k:v for k,v in {**features[l],**core[l]}.items() if k in base}
        write_xml(out,data,plurals)
        counts[(root.name,l)]=len(data)+len(plurals)
print(counts)
