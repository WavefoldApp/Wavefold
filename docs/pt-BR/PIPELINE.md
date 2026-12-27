# Pipeline Wavefold

[English](../en/PIPELINE.md) · [Documentação](INDEX.md)

`dev`: commits de desenvolvimento e tags beta (`v2.0.0-beta`, `v2.0.1-beta`, por exemplo).
`main`: integrações via PR e tags estáveis (`v2.0.0`).
Pushes e pull requests executam testes e compilação de desenvolvimento.
Antes de uma tag, use um commit dedicado no formato `chore(release): wavefold v2.0.0-beta` (com a versão correspondente), validado pelo pipeline.
Tags validam o versionName e a ancestralidade na branch adequada; nenhuma publicação ocorre em push de branch ou PR. As releases são de Android, com notas próprias em texto e APKs verificados, sem banners do projeto original. O Wear OS acompanha o build do telefone; TV não recebe release até validar sua identidade.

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
- **Synthetic AAC and ALAC:** sinais de teste gerados por FFmpeg, decodificação e comparação byte a byte do PCM lossless.
- **Validate Android:** testes JVM de shared e sharedUi, testes unitários do app, casos de ordenação/mixes, Recap anual e orçamentos de memória, seguidos do build de desenvolvimento.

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
PRs, tags e o build assinado apenas restauram; nunca gravam nem removem caches.
O build assinado não reutiliza saídas de tarefas Gradle de builds anteriores.
Os caminhos em cache não incluem APKs, arquivos do projeto, configuração de
assinatura, tokens ou configuração de cache do Gradle. Entradas legadas de
outras famílias não são apagadas pela rotação. A primeira execução pode ser
fria; as seguintes devem usar os caches compatíveis. O relatório de recuperação
e gravação do Actions é a referência para verificar o ganho real.
