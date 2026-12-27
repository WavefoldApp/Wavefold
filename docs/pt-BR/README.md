<div align="center">

<img src="../assets/wavefold-logo.svg" width="96" alt="Ícone Wavefold">

# Wavefold

**Sua música. Sua biblioteca. Seu ritmo.**

[English](../../README.md) · **Português (Brasil)**

Player de música local para Android, de código aberto, com uma experiência personalizada e independente de serviços de streaming.

[Releases](https://github.com/WavefoldApp/Wavefold/releases) · [Desenvolvimento](https://github.com/WavefoldApp/Wavefold/tree/dev) · [Issues](https://github.com/WavefoldApp/Wavefold/issues) · [Licença GPL-3.0](../../LICENSE)

</div>

> [!NOTE]
> O Wavefold está em desenvolvimento. A versão v2.0.0 está na branch [`dev`](https://github.com/WavefoldApp/Wavefold/tree/dev) e ainda não tem uma release estável publicada neste repositório. A branch `main` será a base das versões estáveis após revisão e validação.

## Conheça o Wavefold

O Wavefold nasceu de um fork do [BitChord](https://github.com/TeamBitChord/BitChord), com foco na música que você já possui. A experiência é centrada na biblioteca local: não é preciso criar uma conta ou assinar um serviço para ouvir os arquivos do seu dispositivo.

### Reprodução e áudio

- **Offline:** importe músicas de suas pastas e reproduza-as sem conexão com a internet.
- **Formatos:** MP3, FLAC, WAV, AAC e ALAC, entre outros, de acordo com os decodificadores e a saída compatível com o dispositivo.
- **Controles:** reprodução em segundo plano, fila, continuidade da última sessão, controles de mídia do Android e saídas suportadas, como Bluetooth e USB DAC.
- **Qualidade:** informações do áudio, ReplayGain, transições e opções de reprodução conforme a compatibilidade do aparelho e da configuração.

### Biblioteca e descoberta

- **Seu acervo:** organize faixas, artistas, álbuns, EPs, singles, playlists e pastas personalizadas.
- **Organização:** fixe ou arquive playlists, alterne entre grade e lista e reorganize coleções.
- **Mixes inteligentes:** mixes de escuta e playlists locais baseadas em regras.
- **Metadados:** edite informações de uma música ou de várias faixas, com revisão antes de gravar.

### Uma experiência pessoal

- **Diário musical e estatísticas:** acompanhe seu histórico de escuta por período.
- **Recap:** reveja seu ano musical e salve a playlist da retrospectiva quando disponível.
- **Perfil local:** personalize sua identidade e acompanhe a evolução das insígnias de membro.
- **Backup:** exporte e restaure os dados compatíveis da biblioteca e preferências; os arquivos de áudio não são incluídos.

## Privacidade e funcionamento offline

A reprodução de músicas locais não exige uma conta ou conexão. Histórico, estatísticas e organização são mantidos localmente. Algumas funções opcionais, como consulta de letras ou informações externas, verificação de atualizações e integrações autorizadas pelo usuário, podem usar a rede. O projeto não inclui YouTube Music, Spotify, Ouvir Junto ou Conectar ao PC na sua linha atual de desenvolvimento.

## Integrações opcionais

- **Discord Rich Presence (Social SDK oficial):** compartilhamento opcional da faixa local atual, artista e progresso pelo app Discord instalado; qualidade de áudio e link do projeto opcionais. É um recurso em desenvolvimento para builds com SDK, ainda não validado em release pública.
- **Last.fm e ListenBrainz:** scrobbling opcional com contas autorizadas pelo usuário, sem dependência para reprodução local.

O build normal de código aberto funciona sem o SDK proprietário do Discord. Para um build de teste autorizado com SDK, consulte [Configuração do Discord Rich Presence](https://github.com/WavefoldApp/Wavefold/blob/dev/docs/pt-BR/DISCORD.md).

## Instalação

As versões oficiais serão disponibilizadas em [Releases](https://github.com/WavefoldApp/Wavefold/releases). A versão mínima prevista pela base Android é o Android 8.0 (API 26). A compatibilidade de cada recurso depende do dispositivo.

Enquanto não houver uma versão estável, desenvolvedores podem compilar a branch `dev` ou acompanhar os [artefatos de testes do GitHub Actions](https://github.com/WavefoldApp/Wavefold/actions). Builds de desenvolvimento possuem pacote separado e não substituem uma instalação assinada de produção.

## Desenvolva com a gente

O aplicativo utiliza Kotlin, Jetpack Compose e Gradle. Para experimentar a versão em desenvolvimento:

1. Instale Git, JDK 17 e Android Studio com Android SDK.
2. Clone o repositório e entre na branch `dev`.
3. Configure o SDK conforme o [README de desenvolvimento](https://github.com/WavefoldApp/Wavefold/blob/dev/docs/pt-BR/README.md).

```bash
git clone --branch dev https://github.com/WavefoldApp/Wavefold.git
cd Wavefold
./gradlew :app:assembleDevDebug -Pbitchord.bundleWear=false
```

No Windows, use `gradlew.bat` no lugar de `./gradlew`. As instruções completas de configuração, testes, contribuição e publicação estão na [branch dev](https://github.com/WavefoldApp/Wavefold/tree/dev).

- **`dev`:** desenvolvimento, correções, testes e betas.
- **`main`:** alterações revisadas por pull request, tags e releases estáveis.

Veja o [índice da documentação](INDEX.md) para guias, créditos e segurança.

Encontrou um problema ou tem uma ideia? Abra uma [issue](https://github.com/WavefoldApp/Wavefold/issues). Contribuições devem preservar a estabilidade, a privacidade e a identidade visual do projeto.

## Créditos e licença

Wavefold é um fork de [TeamBitChord/BitChord](https://github.com/TeamBitChord/BitChord). Agradecemos aos autores originais e aos projetos de código aberto que tornaram esta base possível. O código é distribuído sob a [GNU GPL v3.0](../../LICENSE); componentes e recursos de terceiros conservam suas respectivas licenças. A revisão dos recursos herdados e a validação em aparelhos reais precedem as releases estáveis.

O Wavefold é um projeto independente e não é afiliado a Apple, Google ou serviços de streaming.
