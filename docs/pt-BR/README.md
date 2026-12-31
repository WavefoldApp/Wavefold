<div align="center">

<img src="../assets/wavefold-logo.svg" width="96" alt="Ícone Wavefold">

# Wavefold · Redesign experimental

**Biblioteca local, áudio e experiência pessoal.**

[English](../../README.md) · **Português (Brasil)**

[Main](https://github.com/WavefoldApp/Wavefold/tree/main) · [GitHub Actions](https://github.com/WavefoldApp/Wavefold/actions/workflows/pipeline.yml?query=branch%3Are-design) · [Issues](https://github.com/WavefoldApp/Wavefold/issues) · [GPL-3.0](../../LICENSE)

[![Pipeline re-design](https://github.com/WavefoldApp/Wavefold/actions/workflows/pipeline.yml/badge.svg?branch=re-design)](https://github.com/WavefoldApp/Wavefold/actions/workflows/pipeline.yml?query=branch%3Are-design)

</div>

> [!IMPORTANT]
> Esta é a branch experimental Aurora Editorial. Sua próxima versão experimental é `v2.0.0-redesign.6`, independente dos canais Beta e Estável. Um build aprovado não substitui testes em aparelhos reais. Faça backup das configurações da biblioteca antes de alternar canais.

## Escopo atual

Wavefold é um player Android focado em arquivos locais. A reprodução não requer internet nem conta.

### Reprodução e áudio

- **Primeira abertura:** configuração local em três etapas, com foto, banner e seleção da pasta opcionais.
- **Offline:** importe músicas de suas pastas e reproduza-as sem conexão com a internet.
- **Formatos:** MP3, FLAC, WAV, AAC e ALAC, entre outros, de acordo com os decodificadores e a saída compatível com o dispositivo.
- **Controles:** toque na capa quadrada para ampliá-la em uma visualização flutuante; reprodução em segundo plano, fila, continuidade da última sessão, controles de mídia do Android e saídas suportadas, como Bluetooth e USB DAC.
- **Qualidade:** informações do áudio, ReplayGain, transições e opções de reprodução conforme a compatibilidade do aparelho e da configuração.

### Biblioteca e descoberta

- **Seu acervo:** organize faixas, artistas, álbuns, EPs, singles, playlists e pastas personalizadas.
- **Organização:** fixe ou arquive playlists, alterne entre grade e lista e reorganize coleções.
- **By Wavefold:** mixes editoriais automáticos com capas próprias, baseados na biblioteca local, no horário e no histórico de escuta. Mixes sazonais seguem a estação local estimada, e o mix dos últimos três meses usa as reproduções registradas nesse período.
- **Metadados:** edite informações de uma música ou de várias faixas, com revisão antes de gravar.

- **Reprodução local:** as músicas permanecem no dispositivo. A conversão de arquivos fica no aplicativo separado Wavefold Converter.

### Uma experiência pessoal

- **Diário musical e estatísticas:** acompanhe seu histórico de escuta por período.
- **Recap:** reveja seu ano musical com arte anual e um card compacto na Home após a primeira visualização. Salve a playlist da retrospectiva quando disponível.
- **Perfil local:** personalize sua identidade e acompanhe a evolução das insígnias de membro.
- **Backup:** exporte e restaure os dados compatíveis da biblioteca e preferências; os arquivos de áudio não são incluídos.

A linha atual não inclui YouTube Music, Spotify, Ouvir Junto ou Conectar ao PC. Mantenha a reprodução local independente dessas integrações.

## Integrações opcionais

- **Discord Rich Presence (Social SDK oficial):** compartilhamento opcional da faixa local atual, artista e progresso pelo app Discord instalado; qualidade de áudio e link do projeto opcionais. É um recurso em desenvolvimento para builds com SDK, ainda não validado em release pública.
- **Last.fm e ListenBrainz:** scrobbling opcional com contas autorizadas pelo usuário, sem dependência para reprodução local.

**Atualizações:** escolha Estável (apenas versões estáveis), Beta (versões estáveis e pré-lançamentos beta) ou Experimental (pré-lançamentos de redesign). A escolha fica salva localmente; a troca nunca oferece uma versão anterior.

**Complementos:** complementos compatíveis e opcionais usam a identidade do Wavefold. Complementos abertos continuam podendo ser importados pelos endereços existentes. No editor de complementos, escolha **Importar .json** para abrir um arquivo UTF-8 de endereço (até 256 KB), por exemplo `{"url":"https://addon.example.com"}`. As chaves `baseUrl` e `manifestUrl` também são aceitas. Confira o endereço e toque em Testar ou Salvar; o JSON local não instala código executável nem altera configurações de autenticação. Um manifesto sem endereço precisa da URL do servidor. A autenticação exclusiva do BitChord não é suportada; complementos protegidos exigem um serviço de verificação Wavefold configurado explicitamente (não incluído no build público).

O build normal de código aberto funciona sem o SDK proprietário do Discord. Para um build de teste autorizado com SDK, consulte [Configuração do Discord Rich Presence](DISCORD.md).

## Ambiente de desenvolvimento

| Componente | Configuração |
| --- | --- |
| JDK | 21 (execução do build; alvo Java/Kotlin continua 17) |
| Gradle | 9.5.1 (wrapper incluído) |
| Android Gradle Plugin | 9.3.1 |
| SDK de compilação | Android 37.0 |
| SDK mínimo / alvo | 26 / 36 |
| Android Build Tools | 35.0.0 e 37.0.0 |
| NDK / CMake | 27.0.12077973 / 3.22.1 |

As versões nos arquivos Gradle e no [pipeline](../../.github/workflows/pipeline.yml) são a referência em caso de atualização.

```bash
git clone --branch re-design https://github.com/WavefoldApp/Wavefold.git
cd Wavefold
```

Abra o projeto no Android Studio ou configure `ANDROID_HOME` (ou `sdk.dir` em um arquivo local `local.properties`). Instale a [Android CLI oficial](https://developer.android.com/tools/agents/android-cli/download) e os componentes do SDK (ou use o gerenciador de SDK do Android Studio):

```bash
android --no-metrics --sdk="$ANDROID_HOME" sdk install platforms/android-36 platforms/android-37.0 build-tools/35.0.0 build-tools/37.0.0 ndk/27.0.12077973 cmake/3.22.1
./gradlew :app:assembleDevDebug -Pwavefold.bundleWear=false
```

O APK de teste fica em `app/build/outputs/apk/dev/debug/`. O pacote de desenvolvimento é `app.wavefold.player.dev`; o pacote de produção é `app.wavefold.player`. No Windows, execute os comandos Gradle com `gradlew.bat`. Não é necessário ter a chave de assinatura de produção para testar o app.

## Estrutura do projeto

| Diretório | Responsabilidade |
| --- | --- |
| [app/](../../app/) | Aplicativo Android, biblioteca local, player, perfil, configurações e recursos |
| [shared/](../../shared/) | Código Kotlin compartilhado |
| [sharedUi/](../../sharedUi/) | Componentes de interface, temas e testes compartilhados |
| [native/](../../native/) | Componentes nativos |
| [wearos/](../../wearos/) | Companion Wear OS |
| [tools/](../../tools/) | Ferramentas e verificações de regressão |
| [.github/](../../.github/) | Pipeline, políticas de publicação e testes independentes |

## Testes e qualidade

Execute localmente as suítes principais:

```bash
python3 -m unittest discover -s .github/scripts -p 'test_*.py'
python3 .github/scripts/run_wiring_tests.py library
python3 .github/scripts/run_wiring_tests.py interface
python3 .github/scripts/run_wiring_tests.py privacy
./gradlew :shared:jvmTest :sharedUi:jvmTest --no-daemon
./gradlew :app:testDevDebugUnitTest -Pwavefold.bundleWear=false --no-daemon
./gradlew :app:lintVitalProdRelease -Pwavefold.bundleWear=false --no-daemon
```

O GitHub Actions também executa testes de catálogo SQLite com 10 mil e 100 mil faixas sintéticas, testes AAC/ALAC com sinais gerados, e a compilação debug. A validação com um milhão de faixas é reservada a PRs para main, tags ou execução manual com `full_catalog`. Relatórios e builds de teste ficam nos artefatos do workflow. Consulte [Pipeline Wavefold](PIPELINE.md) para os detalhes.

Valide também em um dispositivo Android: reprodução offline, restauração de fila, rotas de áudio, gestos, acessibilidade e fluidez em aparelhos com memória limitada. Testes sintéticos não comprovam sozinhos o desempenho de uma biblioteca real.

## Fluxo de contribuição

1. Crie sua branch de trabalho a partir de `dev`.
2. Faça alterações pequenas, com testes de regressão quando aplicável.
3. Revise `git status` e `git diff --cached` antes de commitar. Remova caches, builds, arquivos temporários, credenciais e materiais legados sem uso; mantenha testes, recursos ativos e licenças.
4. Envie seu pull request para `dev`. A integração de uma versão estável em `main` ocorre por pull request revisado.

Leia [CONTRIBUTING.md](../../CONTRIBUTING.md) e [SECURITY.md](../../SECURITY.md) antes de contribuir ou reportar vulnerabilidades.

## Publicação

- `re-design`: builds experimentais e tags de redesign, como `v2.0.0-redesign.6`.
- `dev`: testes de desenvolvimento e tags beta, como `v2.0.0-beta`, `v2.0.0-beta.1`.
- `main`: releases estáveis, como `v2.0.0`.

Pushes e PRs executam a validação; apenas tags válidas disparam a publicação. A assinatura exige as configurações protegidas e a verificação do certificado conforme [docs/PIPELINE.md](PIPELINE.md). Não inclua chaves, senhas ou arquivos de assinatura no repositório. Antes de distribuir publicamente, revise também as licenças de recursos herdados, incluindo as fontes.

## Créditos

Wavefold é um fork de [TeamBitChord/BitChord](https://github.com/TeamBitChord/BitChord), com identidade e desenvolvimento próprios. Preserva a licença [GNU GPL v3.0](../../LICENSE) e os créditos da base original; veja [MAINTAINERS.md](../../MAINTAINERS.md) e [licenses/](../../licenses/). Componentes de terceiros mantêm suas respectivas licenças.

Para guias técnicos adicionais, consulte o [índice de documentação](INDEX.md).
