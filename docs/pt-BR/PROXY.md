# Suporte a proxy

[English](../en/PROXY.md) · [Documentação](INDEX.md)

O Wavefold pode encaminhar tráfego HTTP e HTTPS opcional por proxy HTTP ou SOCKS5. A opção fica em **Configurações → Rede → Proxy**. A substituição por fonte está disponível na linha de cada complemento adicionado pelo usuário em **Configurações → Fontes**.

## Tráfego encaminhado

Arquivos locais são reproduzidos sem proxy ou internet. Recursos opcionais de rede usam o cliente OkHttp compartilhado, [`Http.client`](../../shared/src/jvmSharedMain/kotlin/app/wavefold/player/data/Http.kt), para requisições compatíveis, incluindo:

- manifesto, pesquisa, metadados e streams de complementos;
- índice e downloads JS de módulos, além de APIs e CDNs acessados pelos módulos em sua área isolada;
- JioSaavn;
- streaming e downloads de áudio (`OkHttpDataSource` do ExoPlayer);
- capas (Coil);
- provedores de letras e requisições compatíveis de scrobbling.

O verificador oficial de atualizações usa cliente próprio e consulta somente o repositório Wavefold no GitHub. Serviços de streaming e salas removidos não fazem parte desse contrato. Quando o proxy está desativado, o seletor responde `Proxy.NO_PROXY` e a conexão é direta.

## Protocolos

| Configuração | Comportamento |
| --- | --- |
| **HTTP** | Envia requisições HTTP ao proxy e abre destinos HTTPS usando `CONNECT`. É a escolha usual para Squid, Privoxy, mitmproxy ou um proxy do roteador doméstico. |
| **HTTPS** | É uma opção distinta, mas a pilha de rede Android não abre TLS *até o próprio proxy*. O OkHttp trata a conexão como proxy HTTP; destinos HTTPS continuam funcionando via `CONNECT`. Use **HTTP** a menos que o proxy espere esse tipo de conexão. |
| **SOCKS5** | Proxy SOCKS5 para HTTP e HTTPS, com suporte a autenticação por usuário e senha. |

A autenticação HTTP usa o mecanismo padrão de desafio/resposta `Proxy-Authorization: Basic`. A autenticação SOCKS5 é realizada pela implementação SOCKS do JDK.

## Configuração por fonte

Um complemento ou módulo adicionado pelo usuário pode escolher:

- **Usar proxy do aplicativo**: segue a configuração global (padrão).
- **Conexão direta**: ignora o proxy, mesmo se o global estiver ativo.
- **Proxy personalizado**: usa endereço e credenciais diferentes para a fonte.

O host do complemento é registrado quando a lista de fontes muda. Quando um complemento resolve uma URL de stream, esse host também é registrado, para que a requisição de áudio siga a mesma decisão. Uma fonte de módulos registra ainda os hosts acessados por JS; o índice e os downloads JS usam a rota da fonte, de modo que um redirecionamento a CDN não caia na configuração global no meio da requisição.

Um host não associado a nenhuma fonte segue a configuração global, inclusive após redirecionamentos de requisições no servidor de um complemento, fora do controle do app. A fonte JioSaavn integrada segue a configuração global; a substituição por fonte é destinada às fontes adicionadas pelo usuário.

## Comportamento em caso de falha

Um proxy configurado nunca é ignorado silenciosamente:

- Proxy global ativo sem host/porta válidos: a requisição falha, sem conexão direta.
- Rota **Personalizada** com endpoint inválido ou desativado: também falha de forma segura.
- Proxy indisponível, credenciais rejeitadas ou destino inacessível: ocorre um erro normal de rede. **Testar conexão** informa se o proxy foi alcançado e diferencia a autenticação rejeitada de endpoint inacessível.

Alterar o proxy global ou a rota de uma fonte descarta as conexões reutilizáveis; uma conexão aberta pela rota anterior não deve transportar uma nova requisição pela rota errada.

## Credenciais

A senha global é armazenada no repositório criptografado de credenciais do app (`AuthStore`), não em preferências de texto simples. A senha por fonte permanece no arquivo de configuração de fonte criptografado. `ProxyConfig` e `SourceProxy` ocultam credenciais na saída de `toString()`, impedindo que uma mensagem de log acidental as revele.

## Limitações

- **Servidores remotos de complementos:** o app Android pode usar proxy na requisição *ao* servidor e na URL de áudio *proveniente* dele. Requisições que o próprio servidor faz a serviços musicais ocorrem no servidor e estão fora do controle do aplicativo.
- **TLS até o proxy:** não suportado pelo Android/OkHttp. Consulte a tabela de protocolos.
- **Tráfego de plataforma:** serviços do Android e outros apps seguem a configuração de rede deles.
- **Sem PAC ou lista de exceções:** cada host HTTP/HTTPS segue o proxy global, salvo indicação de uma rota de fonte registrada.
- **DNS:** o nome do proxy é resolvido no aparelho. A resolução do destino é delegada ao proxy quando o protocolo permite (HTTP sempre resolve o destino; SOCKS5 pode receber o hostname), possibilitando acessar serviços que o DNS do aparelho não consegue resolver.

## Testes

O modelo de proxy, tabela de roteamento e verificador possuem testes JVM em `shared/src/jvmTest/kotlin/app/wavefold/player/data/proxy/`:

- validação de host e porta, incluindo IPv4 e IPv6;
- rotas global, herdada, direta e personalizada;
- registro dos hosts de stream e comparação de nomes sem diferenciar maiúsculas;
- falha segura para endpoints inválidos;
- autenticação HTTP, inclusive credenciais por fonte em endpoint compartilhado;
- autenticação SOCKS5 com e sem usuário/senha;
- login rejeitado, proxy indisponível e conexão direta.
