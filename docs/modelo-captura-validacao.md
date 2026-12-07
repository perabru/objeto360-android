# Registro de captura e validação

Copie esta página para uma nova ficha a cada escaneamento. Anote os resultados enquanto executa o ensaio. Quando um campo não se aplicar, informe o motivo. A amostra sintética permite ensaiar o motor no computador ou no aparelho. Identifique uma captura física e uma entrada sintética em fichas distintas.

## Identificação e objetivo

| Campo | Preencha |
| --- | --- |
| ID escolhido para a sessão, data e responsável | |
| Objetivo do modelo e pessoa que irá usá-lo | |
| Origem das vistas (escaneamento livre, oito fotos manuais ou exemplo sintético) | |
| Objeto, material, opacidade e detalhe assimétrico reconhecível | |
| Aparelho, versão do Android, versão do app e commit/tag | |
| Critério de aceite definido antes da captura | |
| Quem pode acessar as fotos e os modelos exportados | |

## Bancada e aquisição

Descreva a posição da câmera em relação à peça, a distância e a altura que procurou manter, o sentido de giro, o centro marcado, o apoio, o fundo e as fontes de luz. Registre se a imagem foi enquadrada com margem e se há reflexos, sombras ou objetos nos cantos.

No escaneamento livre, anote quando a primeira prévia apareceu, se o modelo ganhou detalhe ao contornar a peça e em qual ponto a captura terminou. Marque abaixo apenas as posições que você escolheu comparar no ensaio manual.

| Ângulo | Objeto inteiro? | Fundo nos quatro cantos? | Contorno e detalhe visível | Feita, refeita ou pendente |
| --- | --- | --- | --- | --- |
| 0° | | | | |
| 45° | | | | |
| 90° | | | | |
| 135° | | | | |
| 180° | | | | |
| 225° | | | | |
| 270° | | | | |
| 315° | | | | |

Preencha após fechar e abrir o app a meio caminho. **Posições que deveriam voltar** ______. **Posições que voltaram** ______. **Ângulo refeito e posições preservadas** ______.

## Geometria e escala

| Campo | Preencha |
| --- | --- |
| Tolerância de máscara e resolução da grade (células por eixo) | |
| Medida usada para calibrar: altura física entre base e topo, em mm | |
| Instrumento, menor divisão e como posicionou a peça | |
| Dimensão independente, instrumento e valor real em mm | |
| Mesma dimensão medida na malha calibrada, em mm | |
| Erro com sinal = modelo − referência | |
| Erro absoluto e percentual em relação à medida independente | |
| Contagem de vértices, faces e detalhe reconhecido na prévia | |
| Cavidade, região ocluída ou detalhe abaixo da resolução | |
| Se trabalhou em escala relativa, quais campos físicos ficam pendentes? | |

Se a altura foi escolhida apenas como número sintético, escreva “altura atribuída”. Para ensaiar a conta, 30,4 mm estimados contra 32,0 mm reais produzem −1,6 mm com sinal e 5% de erro absoluto relativo. Use os dados da sua peça na tabela.

## Comparação de variantes

| Variante | Entrada e parâmetro alterado | Efeito observado na mesma máscara e na largura | Decisão e motivo |
| --- | --- | --- | --- |
| A, referência | | | |
| B, alteração única | | | |

## Verificação de saída

| Arquivo e formato | Unidade declarada | Teste realizado no app ou Kotlin | Destino, resultado e permissão de distribuição |
| --- | --- | --- | --- |
| OBJ | | | |
| STL binário | | | |
| GLB | | | |
| Cancelar exportação | — | O modelo continua disponível? | |
| Compartilhamento | — | O destino escolhido recebeu o arquivo? | |

## Repetibilidade e desempenho

Faça três capturas independentes se esse for o objetivo do ensaio. Repita o processamento da mesma entrada em outra série para isolar o desempenho do motor.

| Sessão física | Medida independente real | Medida no modelo | Erro com sinal e decisão pelo limite acordado |
| --- | --- | --- | --- |
| A | | | |
| B | | | |
| C | | | |

**Amplitude** ______. **Maior erro absoluto** ______. **Ação para a pior tentativa** ______.

**Ensaio de tempo:** aparelho/versão ______, resolução ______, tolerância ______, conjunto de imagens ______, depurador/Profiler ou execução normal ______. Início e fim do trecho medido ______. Aquecimento ______. Tempos 1/2/3 ______ ms. Mediana ______ ms. Registre observações de memória, travamento e capacidade de repetir a operação.

## Aceite

| Verificação | Passou, falhou ou pendente | Evidência e responsável |
| --- | --- | --- |
| Exemplo sintético e testes locais da IDE | | |
| Câmera, oito fotos, máscara e retomada em aparelho | | |
| Prévia 3D, calibração e dimensão independente | | |
| Seletor de documentos, cancelamento e compartilhamento | | |
| APK assinado instalado, versão e atualização ensaiadas | | |
| Limitações comunicadas ao destinatário | | |

**Decisão final e uso autorizado** ______. **Ação, responsável e prazo para o que ficou pendente** ______.
