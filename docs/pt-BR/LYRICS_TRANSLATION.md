# Tradução de letras

[English](../en/LYRICS_TRANSLATION.md) · [Documentação](INDEX.md)

## Visão geral

O Wavefold pode traduzir a letra exibida para o idioma de tradução escolhido ou, se não houver configuração específica, para o idioma do aplicativo. A tradução mantém os tempos da letra original, a posição de rolagem, a linha ativa e o destaque sincronizado à reprodução. Um botão compacto na tela completa de letras alterna as versões original e traduzida.

A tradução é opcional e requer internet. A reprodução local e a letra original não dependem dela. Apenas o texto solicitado é enviado ao provedor: não é um tradutor offline.

## Como usar

1. Abra a tela completa de letras.
2. Toque no botão de tradução ao lado do crédito da fonte.
3. O Wavefold identifica o idioma de destino configurado (ou o idioma do app) e solicita a tradução.
4. Se o idioma detectado for igual ao do aplicativo, a letra original permanece visível e o app explica que não é necessário traduzir.
5. Caso contrário, a tradução aparece com uma breve transição de partículas.
6. Toque novamente no botão para retornar imediatamente ao original.

A letra original permanece na memória e nunca é sobrescrita. Enquanto a tradução estiver selecionada, a faixa compacta da letra atual acima da barra de progresso também usa essa versão. Fechar a tela de letras não troca essa faixa para o idioma original.

## Idioma de destino

O idioma de tradução escolhido em Configurações tem prioridade. Se estiver em branco, o player segue o idioma do aplicativo e depois o idioma efetivo do Android. As variantes regionais e de escrita do chinês são preservadas; códigos de idiomas antigos são normalizados.

## Processo de tradução

`LyricsTranslation` traduz sob demanda:

- Linhas instrumentais vazias são preservadas e nunca enviadas.
- Rótulos de seções e vocais de fundo são traduzidos em trechos independentes.
- Trechos de texto são agrupados em até 3.500 caracteres com delimitadores de uso privado, preservando a correspondência entre a resposta e cada linha.
- Até duas requisições curtas ocorrem simultaneamente, evitando interferência com o áudio sem perder responsividade em letras longas.
- A resposta detecta automaticamente o idioma original.
- Cada requisição tem prazo de 12 segundos e é cancelada se a faixa, a letra ou o idioma do aplicativo mudar.
- Respostas incompletas ou malformadas são descartadas; o original permanece na tela.

A implementação atual usa o endpoint web de tradução leve do Google via HTTPS com `sl=auto`. Não instala um modelo de tradução no aparelho nem exige chave de API. O endpoint não é uma API pública versionada, portanto um mantenedor poderá precisar selecionar outro provedor. A integração está isolada em `LyricsTranslation.kt` para facilitar a substituição.

## Sincronização e animação

Cada `LyricLine` traduzida preserva:

- `timeMs`
- `sungUntilMs`
- posição dos vocais de fundo
- intervalos instrumentais
- posição original na lista

Os limites das palavras do idioma original não descrevem exatamente a frase traduzida, pois ordem e quantidade de palavras podem mudar. Em letras sincronizadas palavra a palavra, o Wavefold projeta o progresso dos caracteres originais sobre a tradução. O destaque segue sustentações, pausas e mudanças de ritmo, em vez de avançar uniformemente. O brilho também usa o envelope vocal original. É uma aproximação para acompanhar a leitura, não um alinhamento semântico de palavras nem uma sincronização fonética no idioma de destino. Letras sincronizadas por linha conservam esse modo. Traduções em cache são reconstruídas com essa sincronização ao carregar; não é preciso apagar o cache nem baixar novamente.

O renderizador interpola dentro dos limites dos glifos, evitando que a posição do cursor na linha seguinte reverta o destaque ao quebrar o texto. Em parágrafos da direita para a esquerda, a direção do destaque e do brilho é invertida.

## Resposta visual

Alternar versões mantém a lista e o relógio de reprodução já montados. Durante 540 ms, partículas pequenas saem das posições dos glifos da linha ativa e das linhas vizinhas imediatas (até 18 por voz). Letras não sincronizadas usam as quatro primeiras linhas. Posições e vetores são armazenados quando o texto é organizado.

Um relógio de animação único é lido somente ao desenhar, evitando recompor, redimensionar ou cortar a lista a cada quadro. Halos suaves utilizam dois círculos, sem camadas extras de desfoque. As partículas aparecem e desaparecem continuamente.

O efeito altera apenas propriedades de desenho e não intercepta toques. A preferência **Reduzir animações** troca o texto imediatamente. O animador Compose respeita a escala de duração do sistema. Colocar o app em segundo plano cancela o efeito; voltar ou reabrir o painel não repete uma transição anterior. Alternâncias rápidas substituem a animação anterior.

## Armazenamento e desempenho

Nenhum pacote de idiomas ou modelo de aprendizado de máquina é baixado.

A tradução usa cache em dois níveis:

- 12 entradas em memória para alternância imediata e faixas recentes;
- arquivos JSON comprimidos em GZIP no `cacheDir` recuperável pelo Android;
- limite de 2 MiB no disco, removendo primeiro as entradas menos recentes;
- chaves SHA-256 derivadas da faixa, idioma de destino e letra original;
- versão do formato para ignorar entradas incompatíveis com segurança.

Uma faixa típica em cache ocupa poucos quilobytes. Limpar o cache do app remove as traduções persistidas sem afetar músicas ou configurações.

## Comportamento em caso de falha

- Falha de rede: mensagem localizada, com a letra original ainda visível.
- Idiomas iguais: nenhuma tela traduzida é criada.
- Alteração de faixa ou idioma: cancela a requisição pendente e reinicia o estado da interface.
- Correspondência de linhas inválida: a resposta inteira é rejeitada, em vez de apresentar traduções em tempos errados.
- Nova alternância após sucesso: utiliza o resultado em memória, sem outra requisição.

## Arquivos

- `shared/src/jvmSharedMain/kotlin/app/wavefold/player/data/lyrics/LyricsTranslation.kt`: agrupamento, detecção da origem, reconstrução de tempos e cache limitado.
- `sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui/player/PlayerLyrics.kt`: alternância, gerenciamento de estado e resposta visual.
- Recursos Android e da interface compartilhada localizam controles e mensagens.

## Checklist de verificação manual

- Traduzir letras em inglês com o Wavefold em espanhol.
- Traduzir novamente e verificar que o resultado em cache é imediato.
- Alternar versões sem perder a linha ativa ou a posição da rolagem.
- Conferir notas sustentadas, pausas vocais e frases em duas linhas: o destaque traduzido deve acompanhar o original, sem retornar na quebra de linha.
- Alternar rapidamente, fechar/reabrir o painel e sair/voltar ao app; as partículas devem terminar e não repetir transições antigas.
- Usar letras em espanhol com o app em espanhol e verificar que não é criada uma tradução.
- Mudar para outro idioma suportado e conferir o novo destino.
- Trocar de faixa enquanto estiver traduzindo e verificar que não aparece texto antigo.
- Ativar **Reduzir animações** e verificar que a transição de partículas é ignorada.
- Limpar o cache do app e verificar que as letras originais continuam funcionando.
