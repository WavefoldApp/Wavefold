# Wavefold

Player musical local para Android, baseado no projeto de código aberto [BitChord](https://github.com/TeamBitChord/BitChord), com identidade e experiência próprias.

> Esta é a branch de desenvolvimento `dev` (Wavefold 2.0.0, prévia 167).
> A branch `main` recebe versões estáveis via pull requests; não é necessário instalar esta prévia para revisar o código.

## Recursos

- Reprodução de arquivos locais sem necessidade de conta ou internet, incluindo formatos populares como FLAC, WAV, AAC e ALAC, conforme suporte do dispositivo.
- Biblioteca com playlists, pastas, fixados, arquivo, mixes, histórico, diário musical, estatísticas e Recap.
- Edição de metadados e organização local, backups de dados, temas e personalização.
- Fila e posição de reprodução restauráveis, controles nativos de mídia, Bluetooth e opções de saída de áudio compatíveis.

A linha atual do Wavefold não inclui integração com YouTube Music, Spotify, Ouvir Junto ou Conectar ao PC. A disponibilidade de recursos depende do aparelho; a prévia ainda necessita de validação física.

## Desenvolvimento

A base Android é Kotlin/Jetpack Compose e Gradle. Consulte os arquivos de configuração para as versões exigidas do SDK/JDK. No diretório raiz, use `./gradlew :app:assembleDevDebug` para uma compilação de desenvolvimento (no Windows, `gradlew.bat :app:assembleDevDebug`). Uma assinatura de produção é configurada separadamente; nunca publique chaves ou senhas.

O snapshot contém código, testes, recursos e documentação da prévia 167. O fluxo de publicação é:

- `dev`: desenvolvimento e prévias/betas;
- `main`: código estável revisado por pull request, tags e releases principais.

Não foi criado nenhum APK ou release nesta publicação da branch. A validação anterior da prévia 167 se refere ao artefato local; os cinco arquivos de fonte SF Pro modificados foram mantidos nas versões já existentes do upstream nesta branch, sem redistribuição de novos binários. A revisão de licenças de recursos herdados deve preceder uma distribuição pública estável.

## Créditos e licença

Wavefold é um fork de [TeamBitChord/BitChord](https://github.com/TeamBitChord/BitChord), e mantém os créditos, histórico de origem e licença [GPL-3.0](LICENSE). Os componentes de terceiros têm suas respectivas licenças. Veja também [MAINTAINERS.md](MAINTAINERS.md) e [notas da prévia 167](WAVEFOLD-PREVIEW167.md).

Wavefold não é afiliado à Apple ou ao Google.

O [pipeline do GitHub Actions](docs/PIPELINE.md) valida as alterações, separa betas de versões estáveis e exige assinatura verificada antes de publicar.
