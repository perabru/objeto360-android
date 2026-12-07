# Marcos da construção do Objeto360

Acompanhe seu próprio aplicativo desde o primeiro registro até o APK instalado. Na versão atual, a raiz do repositório abre como projeto Gradle, `app/` contém o módulo executável e `docs/` guarda observações, parâmetros e evidências. Os quatro marcos históricos até `v1.0.0` usam o layout anterior. Ao abrir uma dessas versões no Studio, selecione a subpasta `android/`. No arquivo didático com o histórico da referência, cada tag identifica um estado reconstruível. No seu repositório, crie as suas tags somente quando o comportamento correspondente puder ser demonstrado.

| Marco de referência | O que abre ou roda no Studio | Evidência que você produz |
| --- | --- | --- |
| `v0.1.0`, primeira tela | Abra `android/`, sincronize o Gradle e use Run no módulo app | O nome do escâner aparece; você consegue localizar o código Kotlin que escreveu o texto. |
| `v0.2.0`, motor Kotlin e testes | Execute os testes locais das máscaras, projeção, voxels e superfície | Uma entrada artificial de forma conhecida produz faces; você consegue explicar um teste que detecta entrada inválida. |
| `v0.3.0`, captura e integração | Rode o app, use as oito posições ou a entrada de exemplo e abra a prévia | Uma posição pode ser refeita, o progresso retorna e um detalhe assimétrico gira com a malha. |
| `v1.0.0`, entrega completa | Abra os exportadores locais, a suíte de testes, o guia e o workflow | Uma ficha identifica escala e limite; o APK que você assina pode ser instalado e testado. |

## Consulte uma versão anterior preservando sua autoria

No [guia de abertura e histórico](../README.md), veja como criar uma cópia separada de um marco com `git worktree`. Quando a IDE reconhecer esse histórico, abra **Git → Log**, pesquise a tag e leia a lista de arquivos alterados. O menu **Compare with Current** permite inspecionar mudanças sem alterar a área de trabalho. Para experimentar o código daquele marco, trabalhe na cópia de consulta e crie nela uma branch local baseada na tag, por exemplo `ensaio/motor`. Ao terminar, volte à sua pasta de autoria. Seus commits, PRs, chaves e releases pertencem ao seu repositório.

## Entregas aula por aula

| Aula | Parte construída | Como demonstrá-la |
| --- | --- | --- |
| 1 | Registro inicial da peça e README | Explique uma característica sentida pelo toque que o contorno frontal esconde. |
| 2 | Projeto Gradle e primeira tela Kotlin | Rode o app no emulador ou aparelho e encontre a revisão que mostra o título. |
| 3 | Estado local e identificação das posições | Mostre oito ângulos distintos; 360° repetiria 0°. |
| 4 | Permissão, prévia e vínculo de CameraX ao ciclo de vida | Negue e conceda permissão num aparelho de ensaio. |
| 5 | Ocupação de posição com foto e miniatura da máscara | Refaça a segunda foto e observe que duas posições continuam ocupadas. |
| 6 | Sessão reaberta e substituição sem perder as demais | Volte após fechar o app e confira quais posições persistiram. Abra um PR de captura. |
| 7 | Classificação de pixels pela cor do fundo | Inspecione um pixel de canto e outro de primeiro plano no depurador. |
| 8 | Ensaios de aceitação e rejeição das máscaras | Faça um teste falhar de propósito, restaure a asserção e execute a suíte. |
| 9 | Convenção de coordenadas e projeção em oito ângulos | Verifique o ponto assimétrico nas vistas a 0° e 90°. |
| 10 | Interseção das máscaras em uma grade de voxels | Mostre por que uma máscara de fundo elimina um centro candidato. |
| 11 | Superfície das células ocupadas e triângulos externos | Um voxel dá 12 triângulos; dois adjacentes dão 20. |
| 12 | Diagnóstico de fundo ruim, posição e concavidade | Registre no PR como reproduzir um defeito e como reconhecer uma limitação da aquisição. |
| 13 | Visualizador interno, giro, zoom e contagens | Localize o degrau no exemplo e confira que o leitor rejeita índice de face inválido. |
| 14 | Altura conhecida, largura independente e unidades de exportação | Uma altura calibrada de 80 mm corresponde a 0,080 m no GLB. |
| 15 | Comparação entre duas variantes | Mude somente a tolerância, compare a mesma borda e registre a decisão. |
| 16 | Salvar pelo seletor, cancelar e compartilhar | Um arquivo concluído abre; cancelar deixa a malha pronta para nova tentativa. |
| 17 | Suíte, tempo no dispositivo, captura independente e CI | Identifique o commit do teste, a mediana das repetições e as condições do aparelho. |
| 18 | APK assinado, release e ensaio de atualização | Vincule a entrega à tag e confirme que versão posterior, assinada pela mesma chave, atualiza a primeira. |

## Quando considerar o trabalho pronto

Uma pessoa que recebe o projeto deve conseguir abrir o módulo Android, sincronizar, passar pelos testes locais e executar o exemplo. Uma pessoa que recebe o APK deve conseguir identificar a versão, salvar o modelo e reconhecer a unidade. A avaliação de um objeto físico exige também as oito fotos em condições registradas, a altura de calibração e uma medida independente. Registre claramente quais evidências você já obteve e quais dependem de acesso a um aparelho ou a um objeto apropriado.

[Guia Git e GitHub](git-github.md) · [Modelo de registro de captura e validação](modelo-captura-validacao.md)
