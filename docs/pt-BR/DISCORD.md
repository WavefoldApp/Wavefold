# Discord Rich Presence · Desenvolvimento

[English](../en/DISCORD.md) · [Documentação](INDEX.md)

O Wavefold implementa Rich Presence por meio do [Discord Social SDK oficial](https://docs.discord.com/developers/discord-social-sdk/development-guides/setting-rich-presence). O adaptador Android utiliza o ID de aplicativo registrado do Wavefold. Não solicita senha, token pessoal, conexão com o gateway, login OAuth, microfone ou permissões de voz.

## Configuração para desenvolvimento

O build normal de código aberto não inclui o SDK licenciado separadamente e informa que a presença não está disponível. Obtenha o SDK Android oficial pelo portal de desenvolvedores do Discord usando uma conta autorizada. Mantenha o arquivo AAR e seu `License-Notices.txt` fora do repositório.

Use as versões do Android SDK e NDK descritas no [README de desenvolvimento](README.md). Para um build de teste local autorizado:

```bash
./gradlew :app:assembleDevDebug -Pwavefold.bundleWear=false \
  -Pwavefold.discordSdkPath=/absolute/path/to/discord_partner_sdk.aar
```

O `License-Notices.txt` associado deve estar ao lado do AAR ou ser informado em `-Pwavefold.discordSdkNoticesPath`. São parâmetros locais de build: não adicione o SDK, cabeçalhos, binários ou credenciais ao Git. No Windows, use `gradlew.bat` com os respectivos caminhos absolutos.

Versão testada no nível da integração nativa: Discord Social SDK 1.11.25943. O SDK proprietário não é redistribuído neste repositório nem no pipeline público padrão. Antes de distribuir um APK combinado, verifique os termos aplicáveis e a compatibilidade com a GPLv3: [termos do Social SDK](https://support-dev.discord.com/hc/en-us/articles/30225844245271-Discord-Social-SDK-Terms).

## Uso em um build com o SDK

1. Instale o aplicativo oficial do Discord para Android e entre nele.
2. Abra Wavefold → Configurações → Integrações → Discord.
3. Ative Rich Presence (desativado por padrão).
4. Reproduza uma faixa local. Se o cliente Discord aceitar a presença, serão exibidos Wavefold, título, artista e progresso. Qualidade de áudio e link do projeto são opcionais.
5. Pause, pare ou desative o recurso para limpar a atividade. A reprodução local continua independente do Discord.

A integração não compartilha caminhos de arquivo, áudio, arquivos de capa ou identificadores da biblioteca. Envia somente metadados exibíveis selecionados pelo usuário. As configurações de privacidade e o comportamento do Discord continuam valendo.

## Verificação

- `WavefoldDiscordPayloadTest` verifica tratamento de metadados, tempo e velocidade de reprodução.
- `tools/wavefold-settings167-tests/check-discord-official.py` verifica a configuração opcional do build, o fluxo de dados locais, traduções e ausência de permissões de microfone.
- A integração nativa compila com o SDK oficial e usa suas interfaces documentadas de Rich Presence.

É necessário testar um build Android e um cliente Discord autenticado em aparelho físico para confirmar a publicação real da presença. Uma prévia visual ou um teste local aprovado não demonstra publicação no Discord.
