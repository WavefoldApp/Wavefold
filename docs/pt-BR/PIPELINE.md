# Pipeline Wavefold

[English](../en/PIPELINE.md) · [Documentação](INDEX.md)

`dev`: commits de desenvolvimento e tags beta (`v2.0.0-beta`, `v2.0.1-beta`, por exemplo).
`main`: integrações via PR e tags estáveis (`v2.0.0`).
Pushes e pull requests executam testes e compilação de desenvolvimento.
Antes de uma tag, use um commit dedicado no formato `chore(release): wavefold v2.0.0-beta` (com a versão correspondente), validado pelo pipeline.
Tags validam o versionName e a ancestralidade na branch adequada; nenhuma publicação ocorre em push de branch ou PR. As releases são de Android, com notas próprias em texto e APKs verificados, sem banners do projeto original. O Wear OS acompanha o build do telefone; o aplicativo Android TV independente foi removido.

## Assinatura

Configure o ambiente protegido `wavefold-release` no GitHub e restrinja a publicação ao mantenedor autorizado. Secrets: `WAVEFOLD_KEYSTORE_BASE64`, `WAVEFOLD_KEYSTORE_PASSWORD`, `WAVEFOLD_KEY_ALIAS`, `WAVEFOLD_KEY_PASSWORD`. Variável `WAVEFOLD_RELEASE_CERT_SHA256`: certificado público esperado, sem espaços ou com dois-pontos. Use a chave de assinatura existente, nunca gere outra para atualizar a instalação. O pipeline recusa publicar sem essas configurações ou sem APKs válidos. A chave do GitHub App é independente e nunca entra na compilação. Nenhuma chave é necessária em PRs.

## Revisão antes de cada commit

- Aguarde o workflow anterior terminar (sucesso ou falha); não interrompa a execução.
- Examine `git status` e `git diff --cached`. Inclua só código, recursos necessários, testes, documentação e licenças.
- Exclua caches, builds, credenciais, dados pessoais, arquivos temporários e materiais legados comprovadamente sem uso.
- Não apague testes, recurso ativo ou licença apenas por parecer antigo. Preserve a origem e os créditos.
- Não faça push forçado; abra PR de dev para main quando houver uma versão estável revisada.
- A publicação das tags depende da conclusão do pipeline e da configuração de assinatura pelo mantenedor.

## Suítes de validação

A publicação é bloqueada se qualquer uma das suítes falhar:

- **Repository and release policies:** integridade dos arquivos rastreados, ausência de credenciais, política de tags, assinatura e pacotes simulados.
- **Static regressions:** três grupos independentes (biblioteca, interface, privacidade), verificando ligações do código e mudanças recentes.
- **SQLite catalog:** dados sintéticos de 10 mil e 100 mil faixas no CI padrão; até um milhão em PR para main, tags ou execução manual `full_catalog`.
- **Codecs e conversão sintéticos:** fixtures AAC/ALAC geradas, comparação PCM lossless e conversão MP3/FLAC com verificação da capa incorporada e dos metadados.
- **Validate Android:** testes JVM de shared e sharedUi, testes unitários do app, casos de ordenação/mixes, Recap anual e orçamentos de memória, seguidos do build debug e lint vital de produção no mesmo grafo Gradle.
- **Paridade de empacotamento (push na dev):** tarefa independente, em paralelo, que gera os APKs de produção com chave descartável e faz as mesmas verificações.

Os testes estáticos não substituem validação física do áudio, gestos e desempenho. Os APKs de desenvolvimento são artefatos do CI, nunca releases públicas do app de produção.

Os trabalhos de CI e release assinado executam no JDK 21 para compatibilidade com o Android Lint; o bytecode do aplicativo continua com alvo Java 17. A validação executa também o Lint vital de produção antes da publicação da tag.

## Cache rotativo de build

O trabalho Android restaura a última geração Gradle compatível com o sistema,
arquitetura, JDK e versão do wrapper antes de compilar. Os testes e APK debug
usam também o cache de tarefas do Gradle. Após a validação bem-sucedida,
um push confiável de `dev` ou `main` salva uma nova geração única por execução.
Quando todas as suítes terminam com sucesso, a tarefa de rotação confirma que o
novo cache está disponível na API do GitHub e só então remove gerações antigas
do mesmo ramo e família. Um upload ausente ou falho mantém o cache anterior.
A validação da tag salva um cache Gradle temporário da mesma execução para o build assinado, evitando uma segunda recuperação fria de dependências. O build assinado restaura esse cache, mas usa `--no-build-cache`, nunca grava cache e gera e verifica os APKs de produção com a chave protegida. Após a publicação bem-sucedida, uma tarefa separada remove apenas os caches temporários daquela tag e execução; se a assinatura ou publicação falhar, o cache fica para novas tentativas. PRs apenas restauram. Arquivos do projeto, chaves, credenciais e saídas assinadas reais não entram no cache. A rotação das branches continua isolada.

A validação do canal da tag roda em paralelo, mas a assinatura aguarda todas as suítes obrigatórias. A validação Android usa uma invocação Gradle com três workers; a paridade de produção roda em paralelo nos pushes à dev/main e pull requests. O SDK instala apenas componentes fixados que faltam e confere a presença dos exigidos. Os tempos reais e restauração/gravação de cache no Actions são a referência para medir o ganho.


## Dependabot e pull requests

O arquivo `.github/dependabot.yml` da branch padrão verifica Gradle (projeto multimódulo raiz) e GitHub Actions semanalmente, abrindo PRs de atualização de versões na `dev`. Plugins Android, Kotlin/Compose, Media3 e bibliotecas Kotlin relacionadas são agrupados; atualizações minor/patch rotineiras são agrupadas para reduzir repetições do CI. Outras atualizações major ficam separadas para revisão. Atualizações de segurança do GitHub são administradas separadamente na branch padrão; esta configuração é para atualizações de versão.

Todo PR para `dev` ou `main`, inclusive do Dependabot, executa as mesmas seis suítes de validação, com empacotamento de produção usando chave descartável. A verificação **Pull request validation** só passa se todas as suítes passarem; pode ser escolhida como status obrigatório nas regras da branch. PRs usam token de leitura, não gravam nem rotacionam caches confiáveis do Gradle, não recebem segredos de assinatura e nunca publicam releases. Não há merge automático. Revise as alterações e espere o CI passar antes de integrar.

As duas branches usam o mesmo pipeline e política de cache Gradle rotativo. Até a primeira promoção do código Wavefold, main ainda contém o app upstream 1.12. Alterações estritamente limitadas aos arquivos de configuração do CI na main legada executam os testes de configuração, sem compilar nem assinar BitChord. Mudanças de aplicativo nessa base falham; PRs do Wavefold executam todas as suítes. Pushes completos nas duas branches executam o empacotamento descartável em paralelo; apenas pushes confiáveis aprovados gravam e rotacionam caches.
