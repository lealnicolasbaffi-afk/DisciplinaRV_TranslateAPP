# Android — versão 0.2.0

## Captura real periódica e acompanhamento visual — 16/11/2026

Substitui o comportamento da seção anterior após relato de que o resultado ainda
parecia igual ao OCR contínuo. A câmera agora habilita apenas preview; a cada 12 s
captura um bitmap real e chama a mesma função de OCR/tradução usada na pausa.
Não exige consenso de OCR ou identidade temporal de regiões para iniciar captura.
O resultado anterior permanece durante o processamento e é substituído em lote.
Contador de capturas e contagem regressiva tornam as atualizações observáveis.

Entre capturas, comparação de patches em previews reduzidos e ajuste afim robusto
acompanham os cantos sem OCR/tradução adicionais. O trabalho visual ocorre em
Dispatchers.Default. A transformação acumulada durante OCR/tradução também é
aplicada antes de apresentar o novo lote. Perda de correspondência invalida o lote
pendente e oculta a sobreposição após 800 ms; o próximo ciclo tenta novamente.
Não é registro 3D ou homografia completa: perspectiva forte, oclusões e objetos
independentes podem invalidar o ajuste. Validação perceptiva permanece pendente.

Build principal/instrumentação e lint passaram. Testes JVM: 46 contabilizados,
44 aprovados e 2 ignorados por fixtures Vosk ausentes. Os testes novos verificam
o agendamento independente de OCR, movimento de superfície, imagem estática e
rejeição de imagem sem correspondências. APK instalado preservando dados no
Samsung SM-S926B. Quatro testes instrumentados passaram: três de OCR/projeção e
um que envia a mesma imagem sintética à função efetivamente usada pela Activity
nos modos automático e pausado, verificando tradução e quadriláteros iguais.
Esse teste controla a imagem e suspende o loop da câmera; não certifica a qualidade
do acompanhamento físico nem o ciclo completo sobre uma cena real.

## Seleção de leitura e tradução periódica — 16/11/2026

Modo ao vivo agora seleciona conteúdo confirmado em uma janela de 900 ms e
inicia ciclos de tradução com intervalo mínimo de 12 s. A seleção favorece
caracteres maiores e quantidade de texto confirmado; não é medição de nitidez.
O conteúdo traduzido é publicado em lote e associado à identidade da região,
enquanto o OCR continua atualizando os cantos com intervalo mínimo de 180 ms.
Pequenas variações textuais preservam a tradução; mudança relevante ou perda
da região a oculta. Não há âncora 3D nem fluxo óptico. Congelamento traduz
imediatamente sem aguardar o intervalo. Troca de idioma, retomada e saída limpam
o ciclo e as associações. A opacidade permanece plena por 250 ms após uma leitura
para evitar pulsação entre análises; o limite de expiração continua em 450 ms.

Build principal/instrumentação e lint passaram. Testes JVM: 45 contabilizados,
43 aprovados e 2 ignorados por fixtures ausentes, incluindo quatro novos testes
de seleção, intervalo, mudança de cena e reinício. APK instalado no SM-S926B
preservando dados. Os três testes instrumentados de OCR/projeção passaram no
aparelho com esta versão. Qualidade perceptiva e acompanhamento em uso real ainda
precisam de conferência; reduzir a frequência não demonstra por si só melhoria.

## Coordenadas do OCR ao vivo em retrato — 16/11/2026

Após relato de regiões giradas no modo ao vivo e necessidade de congelar para
traduzir, substituído o caminho de transformação implícita do MlKitAnalyzer por
reconhecimento direto com a rotação do ImageProxy e conversão explícita dos quatro
cantos para o PreviewView. ImageProxyTransformFactory considera a imagem inteira
rotacionada; CoordinateTransform aplica a projeção para o recorte do preview.
A tela continua em retrato e a tradução continua automática após confirmação
temporal. O congelamento permanece opcional.

Build do app e da instrumentação e lint passaram. Testes JVM: 41 contabilizados,
39 aprovados e 2 ignorados. APK instalado preservando dados no Samsung SM-S926B.
Três testes instrumentados de câmera passaram: OCR sintético, projeção na superfície
e novo caso de cantos horizontais com rotação de sensor de 90/270 graus e recorte.
O novo teste verifica a transformação matemática; não usa a câmera física.
A conferência ao vivo com texto real pelo usuário ainda está pendente e deve
verificar alinhamento, confirmação e tradução sem congelar, mantendo o celular em pé.

## Correção de configuração e centralização — 13/11/2026

Configuração agora abre em diálogo rolável, em vez de expandir um painel fora
da área visível no fim da conversa. Ícones são desenhados no centro geométrico
do botão, sem depender do alinhamento de compound drawables do TextView.
Controle principal circular de 64 dp na câmera; controles auxiliares de 52 dp.
Botões desabilitados reduzem a opacidade do símbolo. Teste instrumentado dedicado
verifica se as ações de preparo e fechamento estão visíveis após tocar em configurar.
Build/lint aprovados e correção conferida visualmente no Samsung SM-S926B:
configurações em diálogo e pausa centralizada no círculo. Três testes de interface/
armazenamento passaram, incluindo o novo teste de configuração; os dois testes de
OCR/projeção também passaram neste ciclo.

## Interface compacta com ícones — 13/11/2026

Ações frequentes usam ícones vetoriais nativos de traço consistente: câmera,
configuração, microfone/parar, importar áudio, ouvir, nova conversa, voltar,
baixar idioma e congelar/retomar. Todos têm descrição acessível e tooltip.
Conversa organizada em cartões com barras de ações, configuração fora do fluxo
principal e avaliações recolhíveis. Avisos de erro permanecem visíveis.
Câmera mantém retrato, preview amplo e nomes dos idiomas por extenso.
Build, testes JVM e lint aprovados; interface instalada e conferida visualmente
no Samsung SM-S926B. TalkBack e fontes ampliadas ainda exigem ensaio específico.

## Ajustes de interface — 13/11/2026

Interface nativa com paleta verde, superfícies claras, tipografia e espaçamento
compartilhados. Conversa com entrada e tradução em cartões e destaque para falar
e traduzir. Gravar/parar alternam conforme o estado. Medições permanecem recolhíveis.
Câmera fixada em retrato, com cabeçalho compacto, tema escuro e controles inferiores;
o preparo mostra “Idioma pronto” quando disponível, preservando a área do preview.

Build principal/instrumentação e lint aprovados com JDK Temurin 21 e SDK 35.
Testes JVM: 41 contabilizados, 39 aprovados, 2 ignorados por fixtures Vosk ausentes.
Instalação por ADB no Samsung SM-S926B/Android 16 preservando os dados.
Quatro testes instrumentados passaram: OCR sintético, projeção, abertura/recriação
da conversa e recuperação de armazenamento isolado. Conferência visual confirmou
interface da conversa, preview real em retrato e congelamento com opção de retomada.
Uma captura inicial desfocada informou ausência de texto legível. Na conferência
final, uma embalagem impressa foi reconhecida e recebeu traduções em português
sobre as regiões na imagem congelada. Há erros de reconhecimento/tradução e fonte
pequena nos blocos densos; isso não comprova estabilidade durante movimento.
Fontes ampliadas, TalkBack, giro físico para ambos os lados e avaliação prolongada
da sobreposição continuam pendentes.

## Estabilização de câmera e projeção na superfície — 09/11/2026

Implementado acompanhamento temporal de regiões por geometria e texto, consenso
antes de traduzir, suavização adaptativa dos quatro cantos e descarte de regiões
perdidas. Sobreposição agora usa projeção em perspectiva dentro do quadrilátero
do texto, com fonte ajustada e cache de layout. Incluídos foco por toque, zoom,
solicitação de OCR próximo de 1280×960 e captura congelada com OCR da imagem exata.
A área do preview permanece com tamanho estável quando as mensagens mudam.

Build principal/instrumentação e lint passaram. Dos 41 testes JVM, 39 passaram
(incluindo 12 novos de acompanhamento) e 2 foram ignorados por falta dos ZIPs.
Dois testes instrumentados passaram no Samsung SM-S926B / Android 16: OCR ML Kit
real sobre imagem sintética e desenho/clipping de tradução em quadrilátero
inclinado. App atualizado por ADB e tela principal reaberta com sucesso.

O acompanhamento é 2D entre resultados de OCR; não usa fluxo óptico nem âncora
3D. Estabilidade perceptiva com movimento, foco, oclusão, imagem congelada e modo
avião ainda exige o roteiro físico de [CAMERA.md](CAMERA.md). Os testes sintéticos
não medem equivalência visual ao Google Lens nem certificam esses cenários.

## Atualização de Hudson: câmera e OCR local — 09/11/2026

Adicionada tradução ao vivo pela câmera traseira com CameraX 1.4.2 e OCR latino
ML Kit 16.0.1 incluído no APK. A tela permite trocar PT/EN, preparar tradução
independentemente de Vosk/TTS e desenhar traduções nas regiões reconhecidas.
Inclui cache limitado, descarte de resultados antigos e liberação da câmera ao sair.

Antes da integração com a versão 0.2.0: build nativo, 23 testes JVM e lint passaram;
o APK foi instalado no Samsung SM-S926B / Android 16, a tela inicial abriu e o
botão da câmera foi confirmado. O aparelho bloqueou antes do ensaio de câmera:
preview, OCR físico, alinhamento e tradução sobre imagem permanecem pendentes.
O resultado no SM-S926B é separado das evidências no SM-A546E descritas abaixo.
Consulte [CAMERA.md](CAMERA.md) para o roteiro físico.

Após integrar com a versão 0.2.0, o build do app e da instrumentação e lint
passaram. Dos 29 testes JVM, 27 passaram e 2 foram ignorados por falta dos ZIPs
oficiais de teste neste ambiente; não houve falhas. A instrumentação não foi
executada neste ciclo. Detalhes em [TESTES.md](TESTES.md).

## Estado da versão 0.2.0 recebida do repositório

Atualizado em 09/11/2026. Código ativo nesta pasta de trabalho. A cópia original em Downloads, a frente iOS e o contrato shared foram preservados.

## Entregue

- APK debug real compilado com SDK 35 e Build Tools 35.0.0; instalado no Samsung SM-A546E, Android 16/API 36, arm64-v8a.
- Fluxo PT-BR ↔ EN-US por turnos de até 20 segundos: gravação PCM/WAV, Vosk local, tradução ML Kit e voz local; edição, replay, áudio de reserva, avaliações e exportação JSON.
- Download explícito dos modelos Vosk por Wi-Fi com SHA-256, limites e importação atômica validada nativamente; importação de ZIPs continua disponível.
- Verificação local ao abrir sem iniciar downloads; atalho para configurações de voz; cancelamento de operações e preservação da rodada ao recriar a Activity.
- Configuração e medições recolhíveis para priorizar a conversa. Ícone e regras explícitas de backup/transferência.
- Scripts PowerShell para build, instalação, preparação e ensaio offline com restauração da rede.

## Verificado

- Build Android, 29 testes JVM e lint passaram. Os 29 testes foram executados com zero falhas e zero ignorados, incluindo os dois ZIPs oficiais. Lint: zero erros; advertências de versões fixadas, internacionalização da UI, ícone monocromático e verificações redundantes de API.
- Três testes instrumentados passaram no aparelho: abertura/recriação da tela, recuperação AtomicFile e importação/abertura nativa dos dois modelos Vosk, com silêncio rejeitado nos dois sentidos.
- Preparação real do app passou no aparelho: modelos Vosk baixados pelo código Android, conferidos e instalados; tradução portuguesa instalada; vozes pt-BR-language e en-US-language selecionadas pelo motor Google.
- Arquivos Vosk extraídos: PT 53.552.717 bytes; EN 70.898.967 bytes. Esses números são arquivos em disco, não RAM.

Tradução e síntese nos dois sentidos passaram em teste instrumentado com modo avião e nenhuma rede ativa. O usuário também confirmou duas rodadas reais de microfone, incluindo EN → PT sem internet; os dois registros JSON passaram no schema comum. Resultados e medições: consulte TESTES.md e as evidências. Testes instrumentados de serviço não contam como as 36 tentativas de fala humana planejadas.

## Limites restantes

A qualidade de reconhecimento/tradução e a latência em uso contínuo exigem avaliação com falantes, ruído e frases reais. O plano de 36 tentativas, memória, bateria e térmica não está concluído. O fluxo é por turnos, com processamento após Parar/20 segundos. A rodada é mantida na recriação da Activity, mas não é restaurada após encerramento do processo; medições já salvas permanecem.

O APK entregue é de desenvolvimento. Publicação em loja, assinatura de produção e conclusão da frente iOS são etapas próprias.
