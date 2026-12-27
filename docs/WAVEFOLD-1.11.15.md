# Wavefold 1.11.15 · recarregamento da biblioteca

- O gesto de puxar a Biblioteca atualiza o índice de áudio do Android também sem login e com YouTube Music desligado.
- A consulta ignora a cópia em memória, sem varrer arquivos individualmente. Busca e Música local reutilizam o índice atualizado.
- Repetir o gesto durante a consulta não inicia outra. A interface sai do estado de atualização em até 15 segundos se o provedor ficar preso, preservando os resultados exibidos em caso de falha.
- Login e YouTube Music ativo: a biblioteca da conta também é consultada, sem apagar o conteúdo já exibido por uma falha de rede.
- Testes JVM específicos exercitam resultado rápido, erro, cancelamento, tempo limite, isolamento entre abas, coalescência e um índice simulado de 50 mil faixas. Requer validação do gesto e do tempo de leitura em Android físico.
- A prévia separada não substitui a instalação anterior nem migra seus dados.
