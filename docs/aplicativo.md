# Objeto360 para Android

O Objeto360 reconstrói a superfície de uma peça a partir dos contornos observados por uma câmera em movimento. O visor combina imagens do CameraX e orientação do aparelho para selecionar pontos de vista e mostrar a superfície enquanto você escaneia. Um exemplo sintético na bancada permite experimentar a inspeção e a exportação antes da primeira captura.

## Abra e execute

1. Clone o repositório no Android Studio ou extraia o ZIP e use **Open**. A pasta a abrir é a raiz que contém `settings.gradle.kts`, `gradlew` e `app/`. Para atualizar um clone antigo, consulte as [instruções de importação](../README.md). Se o Studio perguntar sobre o Gradle, use o **Gradle Wrapper** do projeto.
2. Em **SDK Manager**, instale **Android SDK Platform 35**. Em **Settings → Build, Execution, Deployment → Build Tools → Gradle**, selecione o JDK 17 para o Gradle. O projeto usa Gradle 8.9, Android Gradle Plugin 8.7.3 e Kotlin 2.1.20. A primeira sincronização precisa de acesso aos repositórios de dependências.
3. Em **Device Manager**, crie um dispositivo virtual com Android 8.0 (API 26) ou posterior e gráficos em modo automático. Outra opção é conectar um celular com depuração USB e aceitar o pareamento no aparelho.
4. Selecione o dispositivo e a configuração **app**, depois clique em **Run ▶**. O visor abre diretamente e pede permissão para usar a câmera na primeira execução. Enquadre a peça no visor e toque em **Iniciar escaneamento** para começar. A reconstrução e a exportação funcionam offline.

### Pelo terminal do Android Studio

No macOS ou Linux, execute na raiz do projeto:

```bash
./gradlew testDebugUnitTest assembleDebug
```

No PowerShell do Windows:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

O resumo dos testes fica em `app/build/reports/tests/testDebugUnitTest/index.html`. O APK de desenvolvimento fica em `app/build/outputs/apk/debug/app-debug.apk`. Com um emulador aberto ou celular conectado, a tarefa `installDebug` instala esse APK.

## Primeira experiência no emulador

1. Toque em **Bancada** e depois em **Experimentar exemplo**. A sessão recebe o nome **Exemplo sintético**. O aparelho desenha duas caixas, com a caixa superior deslocada, sob oito ângulos. As oito silhuetas desse conjunto passam por validação automática e chegam confirmadas.
2. Alterne entre **0°** e **90°**. Observe como muda o contorno da caixa superior e como a máscara roxa acompanha as duas peças. Selecione **Gerar modelo**.
3. Ao terminar, toque em **Inspecionar em 3D**. Arraste para girar a peça e aproxime dois dedos para mudar o zoom. O canto deslocado ajuda a distinguir frente e lateral. Os pequenos degraus da superfície vêm da grade usada na reconstrução.
4. Feche a prévia, toque em **Exportar arquivo**, escolha **OBJ** e selecione uma pasta. Repita para **STL** e **GLB**. O compartilhamento abre o seletor de aplicativos do Android e concede ao destino acesso ao arquivo escolhido.
5. Para testar uma escala conhecida, abra **Ajustar silhueta e escala**, informe **50** no campo de altura em milímetros e gere novamente. O OBJ passa a ter altura de 50 unidades numéricas em mm. A altura correspondente no GLB é 0,05 m. A apresentação em tela reenquadra a malha para o espaço disponível.

## Caminhe ao redor da peça

Deixe a peça imóvel e prepare espaço para caminhar. Aproxime a câmera até distinguir o contorno, mantendo fundo visível dos quatro lados. Toque em **Iniciar escaneamento** e mova-se ao redor da peça. Mantenha-a centralizada e a lente aproximadamente na altura do seu centro. Você pode desacelerar para enquadrar um detalhe. O app usa a direção observada pelos sensores para associar cada imagem a uma posição relativa.

O indicador de cobertura avança conforme aparecem novos lados com contorno legível. Parar no mesmo lugar não acrescenta informação sobre as superfícies escondidas. Quando várias vistas revelam a profundidade, surge uma prévia da malha. Continue até chegar ao outro lado do objeto: por exemplo, a alça de uma caneca pode se confundir com o corpo até ser vista de perfil. A superfície externa reconstruída pode preencher o vão da alça se ele ficou oculto nas silhuetas.

Ao completar a cobertura, o aplicativo prepara o modelo e abre a inspeção em 3D. Com vistas suficientes para dar profundidade à peça, **Concluir e ver modelo** permite terminar antes. **Encerrar captura** guarda as imagens disponíveis quando ainda faltam superfícies para formar o modelo. O resultado também fica no histórico da bancada. Quando a câmera permite gravar vídeo junto da análise, a filmagem silenciosa pode ser revista em **Bancada → Filmagens salvas**. **Salvar MP4** copia a filmagem para a pasta escolhida.

## Fotografe manualmente ou corrija uma vista

Use uma peça opaca com silhueta legível, por exemplo um pequeno bloco de madeira com um segundo bloco deslocado sobre ele. Prepare fundo e base da mesma cor, ambos com contraste em relação à peça. Cubra a área de enquadramento com essa cor, inclusive nos quatro cantos. Use luz difusa e mantenha as marcas de ângulo, as mãos e a borda da plataforma fora da foto.

1. Marque na base as posições 0°, 45°, 90°, 135°, 180°, 225°, 270° e 315°. Ponha a peça no eixo de rotação. Apoie o celular na horizontal ou na vertical e conserve essa orientação pela sessão. A câmera deve ficar nivelada e apontar para o eixo. Afaste o celular o bastante para diminuir a mudança de escala entre frente e fundo e deixe margem ao redor da peça.
2. Na **Bancada**, toque em **Fotos manuais**, selecione **0°**, toque em **Abrir câmera** e conceda a permissão. Alinhe o eixo de giro com a guia vertical central. Fotografe e aguarde a imagem e a máscara roxa. A guia é desenhada na tela e fica fora dos pixels usados na reconstrução.
3. Compare base, topo e laterais nas duas miniaturas. Se o roxo engolir uma sombra ou apagar uma borda da peça, melhore a luz ou o contraste e toque em **Refazer foto**. Com a máscara aprovada visualmente, toque em **Confirmar vista**. O app avança para a próxima vista pendente.
4. Gire somente a base 45° em sentido anti-horário visto de cima. A face que estava voltada para a lente em 0° se desloca para a direita da imagem em 90°. Repita até 315°. O ponto de vista do celular, a altura, o zoom e o enquadramento precisam permanecer fixos.
5. Se precisar parar, feche o app. Ao voltar, entre na **Bancada** para acessar a última sessão salva. A bancada marca as vistas já confirmadas com ✓. **Retomar sessão** permite alternar entre conjuntos. Para substituir uma vista específica, toque no seu ângulo e fotografe de novo. Confira a nova máscara, confirme e gere novamente.

### Interprete o resultado

O motor usa os quatro cantos de cada foto para estimar a cor do fundo. A tolerância decide a diferença mínima de cor que coloca um pixel dentro da silhueta. Aumentar esse valor pode retirar parte do objeto. Diminuí-lo pode incluir ruído e sombras. Alterar a tolerância exige conferir de novo as oito vistas. A calibração pela altura só altera a escala do resultado.

No exercício manual, a grade tem 40 células por eixo. Para cada célula, o motor calcula sua projeção nas oito vistas e a conserva quando todas as silhuetas cobrem o ponto projetado. As faces expostas das células conservadas formam a malha. Reentrâncias invisíveis nos contornos ficam preenchidas. Uma superfície com linhas retas pode apresentar degraus. A geometria assume projeções aproximadamente ortográficas e eixo centrado na imagem. Meça uma segunda dimensão da peça para avaliar o erro da sua captura.

| Sintoma | O que conferir |
| --- | --- |
| Câmera traseira indisponível | Teste a experiência sintética no emulador. Para fotografar, disponibilize a câmera traseira no dispositivo virtual ou use um aparelho físico. |
| A silhueta toca a borda | Procure a peça, uma sombra ou a base atingindo o limite da foto. Afaste o celular antes de iniciar outra série com o mesmo enquadramento. |
| O fundo varia nos cantos | Cubra os quatro cantos com material uniforme e evite sombras neles. Confira as mãos e marcas da plataforma. |
| A base ou o topo desaparecem | Compare a máscara com a foto, aumente o contraste da bancada ou reduza a tolerância. Ao alterar a bancada, recapture as vistas afetadas. |
| O modelo fica torcido ou assimétrico | Confira o sentido de giro, os ângulos anotados, a posição do eixo e as fotos em 0° e 180°. |
| Os valores de escala variam entre programas | OBJ e STL dependem da convenção do leitor. Com a altura calibrada, importe os dois em milímetros. GLB grava a geometria calibrada em metros. |

## Estrutura do código

A pasta `app/src/main/java/br/com/pixelacademy/objeto360/` contém os componentes do aplicativo.

| Arquivo | Onde observar |
| --- | --- |
| `FilmActivity.kt` e `FilmCamera.kt` | Exibem o visor, iniciam a captura por botão e conectam os quadros da câmera à reconstrução progressiva. |
| `AutoScanEngine.kt` | Aceita novas vistas a partir da orientação do celular e atualiza a geometria do objeto. |
| `FilmFrames.kt` e `FilmPlaybackActivity.kt` | Extraem os quadros do MP4 e permitem reproduzir e exportar a filmagem. |
| `MainActivity.kt` | Abre sessões, acompanha as oito vistas e orienta revisão, exportação, escala e prévia. |
| `CaptureController.kt` | Solicita os recursos da câmera traseira, vincula Preview e ImageCapture ao ciclo de vida e salva uma foto por disparo. |
| `VistaImagem.kt` | Aplica a orientação EXIF, retira o quadrado central e prepara os 192 × 192 pixels de cada vista. |
| `SessionStore.kt` | Mantém fotos e manifesto por sessão, confirma as máscaras, executa o motor em segundo plano e grava os três formatos. |
| `motor/MotorVisual.kt` | Implementa a segmentação de fundo, as projeções de cada célula, a superfície e a geração da amostra sintética. |
| `motor/Formatos.kt` | Serializa vértices e faces para OBJ, STL binário e glTF binário (GLB). |
| `ObjGeometry.kt` e `MeshView.kt` | Leem a malha OBJ do aparelho e desenham a prévia interativa em OpenGL ES 2. |

Os vídeos ficam em `files/filmagens/` no armazenamento privado. As fotos quadradas e os manifestos ficam no armazenamento privado em `files/sessoes/`. As exportações internas ficam em `files/modelos/`. O seletor do sistema permite guardar cópias em uma pasta que você escolhe. Desinstalar ou limpar os dados apaga o armazenamento privado. As cópias exportadas para uma pasta independente podem ser abertas depois.

## Documentação para aprofundar

- [Gravação de vídeo com CameraX — Android Developers](https://developer.android.com/media/camera/camerax/video-capture?hl=pt-br)
- [Fotografias com CameraX — Android Developers](https://developer.android.com/media/camera/camerax/take-photo)
- [Documentos e arquivos pelo seletor do sistema — Android Developers](https://developer.android.com/training/data-storage/shared/documents-files)
- [Gradle Wrapper — Gradle](https://docs.gradle.org/8.9/userguide/gradle_wrapper.html)
- [glTF 2.0 e GLB — Khronos](https://registry.khronos.org/glTF/specs/2.0/glTF-2.0.html)
