# Integração upstream BitChord v1.12
- Origem: https://github.com/TeamBitChord/BitChord/releases/tag/v1.12
- Tag v1.12, commit 115cde8e (release oficial, 24/12/2026).
- Baseline anterior upstream: v1.11.1, 99f43f4.
- Base Wavefold: 2.0.0 preview 113, pacote privado ARM64. Checkpoint original preservado sem alterações. Nesta prévia 114, por solicitação do usuário, o app chama-se Wavefold e adota app.wavefold.player. É instalação independente da prévia privada, sem migração automática dos dados.
- Integração em cópia isolada por comparação de conteúdo dos dois releases oficiais e merge de três vias com Wavefold.
- Mantidos: identidade, ícones, navegação, biblioteca (pastas, fixados, mixes, recaps, grade/lista, arrasto), perfil, configurações agrupadas, modo local, proteção de privacidade, Connect com porta dinâmica.
- Adaptados: pesquisa na página de coleções conservando os cartões e gestos, ajustes de player em paisagem, Automix, buffer inteligente desligado por padrão, player opcional na tela bloqueada, correções de complementos e letras, melhorias no motor e Karaoke. O player de tela bloqueada solicita permissão do Android apenas quando ativado.
- Não incorporados: playlist natalina específica do BitChord, links do atualizador original, login Discord que depende de token de usuário, alteração automática de descoberta/controle de PC (porta dinâmica existente preservada); nenhuma restauração de Ouvir Junto. Não há implantação do backend original.
- As fontes antigas de Automix substituídas upstream seguem preservadas na prévia 113; a cópia candidata não compila o antigo LoopMix.
- Verificação em aparelho físico permanece pendente (incluindo tela bloqueada, reprodução local sem conexão, uso de CPU/bateria e coexistência de dois apps).

## Verificações desta candidata
- 21 testes oficiais do planejador Automix aprovados (JVM, metadados sintéticos).
- 16 testes de protocolo e preferências do buffer aprovados (JVM, sem tráfego de áudio).
- 7 testes da pesquisa adaptada aprovados (JVM).
- 6316 verificações da organização da biblioteca, menus e persistência aprovadas.
- 108 configurações roteadas, 30 cartões, 17 categorias; 1716 entradas localizadas existentes verificadas; Ouvir Junto permanece desativado.
- Build final Android passou em 4m42s, incluindo R8 e lintVital; APK assinado e verificado com a mesma chave da prévia 113. Pacote app.wavefold.player, nome Wavefold, versionCode 114, 68 aliases de ícone, ARM64. Nova instalação em relação à Prévia Privada.
- O seletor de idioma usa a ordem linguística do idioma de exibição (Collator), incluindo o idioma das traduções de letras; o sistema fica separado no topo. Os 23 idiomas selecionáveis foram preservados. Verificação: 550 pares adjacentes em 25 conjuntos de recursos.
- 8854 verificações de animação Compose de arrasto passaram.
