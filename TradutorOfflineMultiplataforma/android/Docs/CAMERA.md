# Tradução pela câmera

Na tela inicial, toque em **Traduzir com a câmera** e autorize a câmera.
O padrão é inglês → português; toque no botão de direção para inverter.
A tela da câmera permanece na vertical (retrato), mesmo ao girar o celular.
Aponte para texto impresso e use boa iluminação. Toque na imagem para focar e
use dois dedos para ampliar. O app mantém a tela ligada enquanto esta tela está aberta.

O modo ao vivo captura **um bitmap real do preview a cada 12 segundos**, sem
congelar a visualização. A primeira captura ocorre assim que a câmera transmite
e o idioma está disponível. OCR e tradução usam a mesma função do modo pausado,
sem exigir votos ou identificadores do OCR contínuo. Cada lote substitui o anterior
somente quando termina. A tela mostra “Captura N traduzida” e uma contagem regressiva;
mesmo um conteúdo idêntico é recapturado, reaproveitando traduções em cache.

Entre capturas, o texto traduzido permanece e seus cantos acompanham o movimento
visual da imagem por comparação de pequenos patches em previews em tons de cinza.
O processamento ocorre fora da thread da interface. Um ajuste afim com rejeição
de correspondências inconsistentes estima translação, rotação e escala. Não há
novo OCR ou tradução nesse acompanhamento. Perda de acompanhamento por mais de
800 ms oculta o painel; uma captura cuja referência se perdeu durante o processamento
é descartada. A recuperação do conteúdo aguarda a próxima captura periódica.

A tradução é ajustada dentro dos quatro cantos do texto detectado, respeitando
inclinação e perspectiva. Um painel claro cobre a área original; fonte e quebras
são ajustadas à região, com cache de layout para reduzir oscilações. Regiões ainda
não traduzidas recebem contorno discreto. Textos muito densos podem ficar pequenos.

Para ler com a imagem parada, toque em **Congelar imagem para ler**. O OCR é
executado sobre a captura exata mostrada na tela e a tradução continua nessa
imagem, mesmo se o celular se mover. **Retomar câmera ao vivo** reinicia o
acompanhamento. Ao sair da tela, a captura é descartada; não é salva na galeria.

## Preparação e processamento local

O OCR latino ML Kit 16.0.1 vem no APK, sem download separado. A tradução reutiliza
o pacote português do ML Kit já usado na conversa. Se necessário, toque em
**Preparar tradução (com Wi-Fi)**. Esse botão não depende de modelos Vosk ou vozes.
Depois de preparar, teste em modo avião com Wi-Fi desligado. A câmera não salva
fotos, texto reconhecido ou medições de conversa. Nenhum frame é enviado a um
serviço remoto pelo aplicativo.

CameraX 1.4.2 usa a câmera traseira apenas para preview. O OCR recebe o bitmap
já orientado do PreviewView com rotação zero, exatamente como na pausa. Até 12
blocos por captura são considerados. Traduções ficam em cache de até 128 textos
por sessão/direção. O rastreamento usa previews reduzidos a 240 pixels de largura,
com intervalo mínimo de 180 ms, sem guardar fotos na galeria. Trocar idioma,
pausar/retomar ou sair invalida operações e referências anteriores.

## Limites

O acompanhamento é visual 2D por patches e transformação afim; **não é uma âncora
3D nem homografia projetiva completa**. Mudanças fortes de perspectiva, movimento
rápido, reflexos, superfícies sem textura e oclusões podem causar perda ou deriva.
Vários objetos movendo-se independentemente podem invalidar o ajuste global.
A câmera continua ao vivo enquanto a tradução é calculada; o movimento observado
durante esse período também é aplicado aos cantos antes de publicar o resultado.
Não há reconstrução da textura original. A qualidade perceptiva exige teste físico;
os testes sintéticos não demonstram equivalência a aplicativos comerciais.

## Verificação física

1. Abrir câmera, aceitar permissão e confirmar preview sem travamento.
2. Apontar para “The station is two blocks away.” em inglês → português;
   confirmar tradução em português na região do texto.
3. Manter imóvel por 10 s, depois fazer pequenos tremores: verificar oscilação
   dos cantos, fonte e quebras de linha.
4. Inclinar a folha e mover lateralmente devagar: verificar perspectiva e atraso.
5. Trocar “EXIT” por “ENTRY” no mesmo lugar: a tradução antiga deve desaparecer
   e o conteúdo novo deve aparecer na captura periódica seguinte. Repetir com duas placas de texto igual lado a lado.
6. Cobrir o texto, sair do enquadramento e fazer um movimento rápido; verificar
   que traduções sem região visível não permanecem indefinidamente na tela.
7. Congelar, mover o aparelho, trocar direção e preparar tradução se necessário:
   a captura deve continuar parada com tradução alinhada. Retomar e conferir o ao vivo.
8. Girar o celular para ambos os lados e confirmar que a tela permanece em retrato;
   testar texto perto das bordas e zoom/foco por toque.
9. Sair/reabrir, bloquear/desbloquear e negar permissão: não deve haver crash.
10. Com pacote preparado, repetir ambos os sentidos em modo avião/Wi-Fi desligado.

Os testes JVM usam sequências sintéticas de geometria/texto. Os testes
`CameraSurfaceTest` usam OCR ML Kit real sobre bitmap sintético e desenho Android
em um quadrilátero inclinado; não substituem o roteiro de câmera acima.

Fontes: [OCR local ML Kit](https://developers.google.com/ml-kit/vision/text-recognition/v2/android),
[CameraX ML Kit Analyzer](https://developer.android.com/media/camera/camerax/mlkitanalyzer)
e [projeção de quatro pontos no Android](https://developer.android.com/reference/android/graphics/Matrix#setPolyToPoly(float%5B%5D,int,float%5B%5D,int,int)).
