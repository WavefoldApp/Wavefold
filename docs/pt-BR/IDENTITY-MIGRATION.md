# Identidade interna do Wavefold

A branch experimental Android usa o namespace `app.wavefold.player` para
código, recursos compartilhados, JNI, bibliotecas nativas próprias e configuração.
Os identificadores de instalação e a assinatura Android continuam os mesmos.

As preferências comuns são migradas uma única vez, preservando valores já
existentes no destino e os arquivos anteriores para recuperação. Preferências
criptografadas mantêm seus identificadores de armazenamento, que fazem parte
do contrato de criptografia. Tarefas agendadas, atalhos, widgets e ícones antigos
continuam compatíveis. Backups e metadados anteriores de letras continuam legíveis.
Protocolos existentes de áudio e relógio mantêm seus identificadores de
compatibilidade; eles não representam a marca do aplicativo.

Direitos autorais, licenças, atribuições e recursos externos originais são
preservados. Não inventamos novos servidores nem imitamos autenticação legada.

Versões experimentais usam `vMAJOR.MINOR.PATCH-redesign.N`, partem da
`re-design` e são pré-lançamentos, excluídos das atualizações normais dos
canais Estável e Beta.
