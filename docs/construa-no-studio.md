# Construa o Objeto360 no Android Studio

Comece com uma pasta sua e uma pergunta pequena: o aplicativo lembra que a próxima foto será a 45°? Trabalhe em uma janela do Studio com seu projeto e em outra com a referência. Em cada etapa, implemente uma ligação, rode o teste indicado e só então compare com a tag do kit. Assim você descobre em que ponto uma foto se torna um conjunto de pixels e onde esses pixels viram um arquivo 3D.

## 1. Primeira tela que compila — v0.1.0

Para construir a sua versão do zero, use **New Project → Empty Views Activity**, escolha Kotlin, informe o pacote `br.com.pixelacademy.objeto360` e selecione a pasta `Objeto360` em **Save location**. Nessa pasta ficarão o módulo `app/` e o arquivo `settings.gradle.kts`. Para acompanhar pelo código completo atual, [clone o projeto pelo Android Studio](../README.md) e abra a raiz. Se baixou especificamente o primeiro marco histórico `v0.1.0`, abra a subpasta `android/` desse marco por **File → Open**. A referência usa Gradle Wrapper 8.9, Android Gradle Plugin 8.7.3, Kotlin 2.1.20, JDK 17, SDK de compilação 35 e Android 8/API 26 como mínimo. O Android Studio pode solicitar o SDK e as dependências na primeira sincronização. Confira o SDK em **SDK Manager**, o JDK do Gradle nas configurações e execute **Sync Project with Gradle Files**. Preserve as versões compatíveis do template que já funcionou ou use a configuração completa do marco, sem misturar versões entre os dois.

No painel **Project**, localize `app/src/main/java/br/com/pixelacademy/objeto360/MainActivity.kt`. Nas próximas etapas os caminhos de código partem desse pacote. Para criar uma classe ou arquivo use **New → Kotlin Class/File**. Aplique a atividade abaixo no seu projeto de exercício. Ela desenha uma bancada nativa com um comando e conserva o índice quando a tela é recriada.

```kotlin
package br.com.pixelacademy.objeto360

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private var indice = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        indice = savedInstanceState?.getInt("indice") ?: 0
        val coluna = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val legenda = TextView(this)
        fun mostrar() { legenda.text = "Objeto360 · posição ${indice + 1}/8 · ${indice * 45}°" }
        mostrar()
        coluna.addView(legenda)
        coluna.addView(Button(this).apply {
            text = "Próxima posição"
            setOnClickListener { indice = (indice + 1) % 8; mostrar() }
        })
        setContentView(coluna)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("indice", indice)
        super.onSaveInstanceState(outState)
    }
}
```

No manifesto, confirme que `.MainActivity` é a atividade iniciada por `MAIN` e `LAUNCHER`. Rode **Run ‘app’**. O primeiro toque vai de 0° a 45°, o oitavo volta a 0°. No quarto ângulo, gire o aparelho: o índice reaparece. Faça o commit. Compare sua implementação com o texto [MainActivity do primeiro marco](marcos/inicio/MainActivity.kt.txt) ou com `v0.1.0` no Git Log. Se os cliques não alterarem a legenda, confira se instalou o listener no mesmo botão colocado na coluna.

## 2. Monte o motor por dentro, fora da câmera — v0.2.0

Crie o pacote `br.com.pixelacademy.objeto360.motor` e nele `MotorVisual.kt`. Uma forma de reduzir erros é construir a entrada, testar a máscara e depois permitir que o restante do aplicativo dependa dessa interface. Crie primeiro as classes de dados:

```kotlin
package br.com.pixelacademy.objeto360.motor

data class Vista(val anguloGraus: Double, val largura: Int, val altura: Int, val pixels: IntArray)
data class Mascara(val anguloGraus: Double, val largura: Int, val altura: Int, val pixels: BooleanArray)
data class Ponto3D(val x: Double, val y: Double, val z: Double)
data class Triangulo(val a: Int, val b: Int, val c: Int)
data class Malha(val vertices: List<Ponto3D>, val faces: List<Triangulo>, val alturaMm: Double?)
```

No mesmo pacote, desenvolva `object MotorVisual` em rodadas. Os tipos acima compilam sozinhos. Acrescente um método de cada vez e use os testes correspondentes de [MotorVisualTest.kt](../app/src/test/java/br/com/pixelacademy/objeto360/motor/MotorVisualTest.kt) como exemplos de entrada e critério de saída.

1. **Converta a fotografia em uma máscara.** Escreva `fun segmentar(vista: Vista, tolerancia: Int = 48): Mascara`. Os pixels vêm por linha; `vista.pixels[y * vista.largura + x]` localiza uma cor. Separe os três canais com `(cor ushr 16) and 255`, `(cor ushr 8) and 255` e `cor and 255`. Estime o fundo com a mediana por canal em quatro amostras dos cantos. Compare a soma dos quadrados das diferenças com `tolerancia * tolerancia`. Monte uma `BooleanArray`, com `true` quando o pixel deve compor a peça. Rejeite cantos inconsistentes, máscara quase vazia, primeiro plano excessivo e borda tocada. Rode `fundoEContornoSaoIdentificaveis` e `rejeitaFundoDesigualCampoVazioBordaEExcesso` no ícone verde do editor.
2. **Faça uma vista prever uma coluna da imagem.** Escreva `reconstruirMascaras(mascaras, resolucao, alturaMm, verificarCancelamento)`. Use uma origem e uma escala comuns, evitando redimensionar cada contorno isoladamente. Para um centro de voxel, calcule `u = floor(cx + x * cos(a) + z * sin(a))` e `v = floor(cy - y)` em coordenadas de imagem; `a` está em radianos e `x, y, z` nessa conta são deslocamentos na escala comum das vistas. Descarte centros projetados no fundo ou fora dos limites. Para a célula sobrevivente, marque `ocupada[(yIndice * n + zIndice) * n + xIndice] = true`. Cheque a cobertura angular e a igualdade das dimensões das vistas antes de percorrer a grade. Um ponto assimétrico deve projetar +X à direita em 0° e +Z à direita em 90°.
3. **Transforme os limites do volume em triângulos.** Na função privada `superficie`, visite cada célula ocupada e seus seis vizinhos. Na parte em que o vizinho for vazio ou cair fora da grade, forme um quadrado externo de cantos `a, b, c, d` em ordem consistente e emita `Triangulo(a,b,c)` e `Triangulo(a,c,d)`. Reutilize vértices pelo índice do canto da grade. Um voxel tem 12 triângulos e dois voxels adjacentes têm 20. Acrescente a escala opcional no retorno: multiplique todos os eixos por `alturaMm / (maxY - minY)` quando a altura tiver sido informada. Rode `triangulosFormamSuperficieComNormaisExternas` e `alturaAplicadaUmaVezNosTresEixos`.
4. **Ligue as etapas.** Implemente `reconstruir(vistas: List<Vista>, resolucao: Int = 40, tolerancia: Int = 48, alturaMm: Double? = null, verificarCancelamento: () -> Unit = {}): Malha`. Segmente cada `Vista`, depois entregue a lista a `reconstruirMascaras`. Nos laços maiores invoque `verificarCancelamento()` entre etapas e fatias da grade. Implemente `exemploSintetico(numeroVistas: Int = 12, tamanho: Int = 96): List<Vista>` projetando duas caixas de cores contrastantes, com a superior deslocada. Para a tela do marco, peça **oito** imagens de 192 × 192. Crie um botão para chamar o motor fora da thread da interface: um `ExecutorService` de uma única thread faz o cálculo; `runOnUiThread` exibe a contagem. O [exemplo de Activity do motor](marcos/motor/MainActivity.kt.txt) mostra essa ligação. Rode a classe de testes do motor e depois toque no botão no aparelho.
5. **Feche a rodada.** Com `MotorVisual.exemploSintetico(8, 192)`, `resolucao = 40` e `tolerancia = 48`, a referência encontra **2.252 vértices e 4.500 triângulos**. Uma implementação que usa grade, ordenação ou geometria sintética diferentes pode dar outra contagem; compare primeiro a área das máscaras, as projeções e as propriedades da superfície. Verifique no diff de `v0.1.0` a `v0.2.0` onde surge o pacote puro. Os testes locais e o botão devem demonstrar o motor mesmo quando a câmera está ausente.

Para evoluir com commits que sempre compilam, mantenha a primeira tela enquanto prepara os tipos e os testes. Adicione a chamada ao método seguinte somente quando ele existir. A referência inclui os escritores em `motor/Formatos.kt` e expõe `MotorVisual.escreverObj`, `escreverStl` e `escreverGlb`. Construa e teste o OBJ primeiro para ligar o visor; os outros formatos podem entrar na etapa de entrega.

## 3. Ligue CameraX, armazenamento e motor — v0.3.0

No Gradle do módulo `app` confira Activity 1.10.1, Lifecycle LiveData 2.8.7, Core 1.15.0 e os artefatos CameraX `camera-core`, `camera-camera2`, `camera-lifecycle` e `camera-view` em 1.4.2, como na referência. Os testes usam JUnit 4.13.2. Em `MainActivity.kt`, passe a herdar de `ComponentActivity` com o import `androidx.activity.ComponentActivity`. Ela participa do ciclo de vida e permite registrar o resultado de permissão. No manifesto declare `android.permission.CAMERA` e a câmera como recurso opcional para que a demonstração sintética continue acessível.

**A. Faça uma foto chegar a uma função.** Crie `CaptureController.kt` com `CaptureStage` (CLOSED, OPENING, READY, TAKING) e `CaptureController(owner: ComponentActivity, previewView: PreviewView, onState: (CaptureStage, String) -> Unit)`. Em `open()` obtenha o `ProcessCameraProvider`; conecte `Preview` ao `surfaceProvider`, crie o `ImageCapture` com o mesmo aspecto e associe ambos por `bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, photo)`. Em `take(onFile: (File) -> Unit)` reserve um JPEG temporário, chame `takePicture` e entregue-o a `onFile` somente no retorno de sucesso. Remova temporários de tentativas falhas. O botão de foto só fica habilitado em READY. Exponha `close()` para soltar o vínculo e invalidar callbacks que chegaram depois do fechamento. Na Activity registre a permissão antes de disparar o diálogo. Teste negar, conceder, sair e voltar antes de tratar máscaras. Durante esse primeiro ensaio o callback pode exibir o tamanho do arquivo e apagá-lo.

**B. Dê um destino aos pixels.** Em `VistaImagem.kt` crie `preparar(foto: File): Bitmap`, `vista(bitmap: Bitmap, angulo: Int): Vista`, `foto(vista: Vista): Bitmap` e `silhueta(mascara: Mascara): Bitmap`. Em `preparar` respeite a orientação EXIF, recorte ao centro e produza a dimensão comum da bancada, 192 × 192. Em `vista` obtenha a cor de cada pixel uma única vez com `Bitmap.getPixels`. Passe o ângulo da posição; a imagem da vista 2 corresponde a 90°. Mostre a foto ao lado de um bitmap em que o primeiro plano da máscara tenha uma cor distinguível. Use uma peça inteira sobre fundo uniforme para verificar os quatro cantos.

**C. Persista uma sessão completa.** Em `SessionStore.kt` crie `ScanSession` com um ID, oito nomes de arquivo opcionais, conjunto de índices confirmados, índice selecionado, tolerância, altura opcional e modelo atual. `ScanState` reúne a sessão, a indicação de operação em curso e a mensagem à tela. Exponha `SessionStore.get(context)` e `state: LiveData<ScanState>`. Use `applicationContext` e uma fila de trabalho. A Activity adota a seguinte ligação após criar sua prévia e seus controles (o trecho mostra os eventos dentro de `onCreate`):

```kotlin
val store = SessionStore.get(this)
val capture = CaptureController(this, preview) { _, mensagem ->
    cameraHint.text = mensagem
}
fotografar.setOnClickListener { capture.take(store::receive) }
confirmar.setOnClickListener { store.confirm() }
gerar.setOnClickListener { store.generate() }
store.state.observe(this) { estado -> render(estado) }
```

Aqui `preview` é a sua `PreviewView`, `cameraHint` é um `TextView`, os três controles são seus `Button` e `render(ScanState)` atualiza rótulos, miniaturas e habilitação. Em `receive(file: File)` prepare o bitmap, dê à imagem um nome novo no diretório `filesDir/sessoes/<id>` e grave `sessao.json` com `AtomicFile`. A troca da foto mantém as outras sete, remove a confirmação apenas do índice alterado e invalida o modelo anterior. `inspect(s)` calcula a prévia de `s.index`; `confirm()` valida novamente, guarda o índice e avança para o próximo pendente. Ao iniciar o app, recupere o último ID salvo em preferências; `history()` e `resume(id)` permitem escolher outra sessão. Teste fechar com três fotos e refazer a segunda depois de voltar. O contador fica em três e somente a nova máscara pede confirmação.

**D. Reconstrua com os arquivos da sessão.** Em `generate()` recuse entradas com menos de oito confirmações. Leia as fotos em ordem de índice, chame `VistaImagem.vista(bitmap, i * 45)` e libere cada bitmap intermediário. Na fila do store use:

```kotlin
val mesh = MotorVisual.reconstruir(views, 40, session.tolerance, session.heightMm) {
    if (cancelado.get()) throw java.util.concurrent.CancellationException()
}
```

Neste trecho `views` é a lista de oito `Vista`, `session` é a `ScanSession` do trabalho e `cancelado` é seu `AtomicBoolean`. Faça `cancel()` sinalizar o mesmo indicador. Escreva os formatos prontos em `filesDir/modelos/<novo-id>`. Só associe esse novo ID e `mesh.faces.size` à sessão depois do sucesso de todas as escritas previstas. Limpe arquivos parciais em caso de erro. O botão **Experimentar exemplo** alimenta o mesmo fluxo com imagens de `MotorVisual.exemploSintetico(8, 192)` previamente segmentadas. **Teste:** com sete fotos confirmadas a geração fica indisponível; com oito válidas sai um modelo. Cancelar deve manter as vistas e permitir tentar novamente.

**E. Abra a geometria que você escreveu.** Crie `ObjGeometry.kt` com `read(reader: Reader, maxVertices: Int = 300_000, maxTriangles: Int = 180_000): ObjMesh`. Transforme os índices positivos OBJ de base 1 em índices de base 0, valide-os e prepare posições e normais para desenhar. Rode `ObjGeometryTest`. Em `MeshView.kt` implemente `MeshView(context: Context, mesh: ObjMesh) : GLSurfaceView(context)` com um `Renderer` OpenGL ES 2. A Activity resolve `store.modelFile(sessao, "obj")`, lê com `arquivo.bufferedReader().use { ObjGeometry.read(it) }` na fila e cria `MeshView(this, meshDeExibicao)` na thread principal. Conecte arrasto e pinça e ofereça os botões de giro e zoom. A cópia centrada para a tela tem outro espaço de coordenadas: as medidas e a exportação usam a malha original do motor. Teste o triângulo mínimo da aula 13 antes de abrir a peça completa.

## 4. Exporte pelo seletor e feche a versão — v1.0.0

1. Dentro de `motor/Formatos.kt`, faça cada escritor receber `Malha` e `OutputStream`. Em OBJ grave linhas `v` e `f`, somando 1 a cada índice; em STL binário grave 80 bytes de cabeçalho, quatro para a quantidade e 50 por triângulo; em GLB prepare os blocos JSON/BIN alinhados em quatro bytes e converta mm em m somente quando houver calibração. Os testes `objEStlContemMesmosTriangulosEIndices` e `glbUsaMetrosQuandoAlturaFoiCalibrada` conferem estrutura, contagem e escala.
2. Na Activity, ao tocar **Exportar arquivo**, escolha `obj`, `stl` ou `glb`. Guarde o ID do modelo e a extensão enquanto o seletor está aberto. Lance `Intent.ACTION_CREATE_DOCUMENT` com `CATEGORY_OPENABLE`, MIME `model/obj`, `model/stl` ou `model/gltf-binary` e o nome sugerido. No retorno, chame `store.export(modelId, ext, uri)` quando o resultado for positivo e a URI existir. O store usa `contentResolver.openOutputStream(uri, "wt")` e copia os bytes do modelo correspondente. Salve ID e extensão no estado da Activity para uma recriação enquanto o seletor estiver aberto. **Teste:** salve na memória local, cancele a segunda tentativa e confirme que o modelo anterior continua no visor.
3. Para **Compartilhar**, use o `FileProvider` do AndroidX Core já presente. Declare-o com a autoridade formada pelo `applicationId` e pelo sufixo `.files`, `exported=false` e permissão de URI temporária. Em `res/xml/model_paths.xml` exponha exclusivamente `<files-path name="modelos" path="modelos/" />`. Use `FileProvider.getUriForFile`, `Intent.ACTION_SEND`, `EXTRA_STREAM`, `FLAG_GRANT_READ_URI_PERMISSION` e `Intent.createChooser`. Abra o compartilhamento e examine o arquivo recebido pelo destino disponível.
4. Em **Run**, execute as duas classes de testes. Gere o APK debug em **Build**. No aparelho, percorra **Nova captura → oito confirmações → Ajustar silhueta e escala → Gerar modelo → Inspecionar em 3D → Exportar arquivo**. Verifique também a retomada e o cancelamento. Preencha a [ficha de validação](modelo-captura-validacao.md) com altura usada e largura independente. No marco `v0.3.0` a referência já reúne essas integrações; `v1.0.0` acrescenta a entrega documentada e a verificação contínua. Sua sequência de commits pode separar a exportação do restante da captura.
5. Siga o [guia de Git e GitHub](git-github.md) para revisar seu PR, atualizar código/nome de versão, usar **Generate Signed Bundle / APK**, testar a instalação assinada e associar a release ao commit. O workflow da referência roda a suíte e a montagem sem as fotos privadas ou a chave de assinatura. Compare os dois últimos marcos no Log e confirme quais arquivos possibilitam que outra pessoa reproduza e mantenha seu trabalho.

Se algo falhar, volte ao último ponto com uma evidência concreta. Câmera ativa sem arquivo pede um breakpoint no callback de `takePicture`. Arquivo salvo sem miniatura pede conferir `VistaImagem.preparar` e `SessionStore.inspect`. Oito miniaturas sem modelo pedem inspecionar confirmações, ângulos e segmentação. Modelo que gira, mas não salva, pede examinar a URI do seletor e a abertura do fluxo de saída. Essa sequência evita trocar parâmetros de reconstrução quando o erro está em outra parte do aplicativo.
