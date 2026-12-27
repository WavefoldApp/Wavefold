# Pipeline Wavefold

`dev`: commits de desenvolvimento e tags beta (`v2.0.0-beta.1`, por exemplo).
`main`: integrações via PR e tags estáveis (`v2.0.0`).
Pushes e pull requests executam testes e compilação de desenvolvimento.
Tags validam o versionName e a ancestralidade na branch adequada; nenhuma publicação ocorre em push de branch ou PR. As releases são de Android, com notas próprias em texto e APKs verificados, sem banners do projeto original. O Wear OS acompanha o build do telefone; TV não recebe release até validar sua identidade.

## Assinatura

Configure o ambiente protegido `wavefold-release` no GitHub e restrinja a publicação ao mantenedor autorizado. Secrets: `WAVEFOLD_KEYSTORE_BASE64`, `WAVEFOLD_KEYSTORE_PASSWORD`, `WAVEFOLD_KEY_ALIAS`, `WAVEFOLD_KEY_PASSWORD`. Variável `WAVEFOLD_RELEASE_CERT_SHA256`: certificado público esperado, sem espaços ou com dois-pontos. Use a chave de assinatura existente, nunca gere outra para atualizar a instalação. O pipeline recusa publicar sem essas configurações ou sem APKs válidos. A chave do GitHub App é independente e nunca entra na compilação. Nenhuma chave é necessária em PRs.

## Revisão antes de cada commit

- Examine `git status` e `git diff --cached`. Inclua só código, recursos necessários, testes, documentação e licenças.
- Exclua caches, builds, credenciais, dados pessoais, arquivos temporários e materiais legados comprovadamente sem uso.
- Não apague testes, recurso ativo ou licença apenas por parecer antigo. Preserve a origem e os créditos.
- Não faça push forçado; abra PR de dev para main quando houver uma versão estável revisada.
- A publicação das tags depende da conclusão do pipeline e da configuração de assinatura pelo mantenedor.
