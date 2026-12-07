# Git e GitHub no Android Studio

Você está desenvolvendo um aplicativo Kotlin no módulo `app/` e escrevendo as decisões de captura em `docs/`. A pasta que contém `settings.gradle.kts` é, ao mesmo tempo, a raiz do projeto Gradle e a raiz Git. Abra essa pasta no Android Studio. A referência do curso pode ficar em uma pasta separada para que a comparação entre sua implementação e o exemplo permaneça disponível.

## Da primeira tela ao primeiro envio

1. Instale o Git e abra **Settings → Version Control → Git → Test** no Studio. No macOS, as configurações ficam no menu **Android Studio**. No GitHub, crie sua conta e confirme o endereço de e-mail. Em **Settings → Emails** do site, você pode obter um endereço noreply para assinar seus commits sem divulgar seu e-mail pessoal.
2. Abra sua pasta **Objeto360** pelo Studio. Escreva a apresentação em `README.md` e uma observação sobre a peça em `docs/observacao.md`. Em um projeto criado do zero, procure **Create Git Repository** pela busca de ações e escolha a pasta onde está `settings.gradle.kts`. Se você clonou a referência do GitHub, o clone já traz a pasta `.git`. Confira a raiz reconhecida em **Settings → Version Control → Directory Mappings**.
3. Em **Commit**, selecione os dois arquivos, examine o conteúdo e grave a mensagem `docs: descreve a peça do primeiro ensaio`. Informe nome e e-mail se aparecer a solicitação de identidade. Pelo seletor de branches, renomeie a inicial para `main` quando necessário. A janela **Git → Log** mostra o commit e seu identificador.
4. Conecte sua conta em **Settings → Version Control → GitHub** usando o navegador. **Share Project on GitHub** cria o remoto e envia a branch ao seu repositório. Para um repositório vazio já criado no site, use **Git → Manage Remotes**, nome `origin` e o endereço HTTPS do seu projeto. Em **Push**, confirme o nome da branch e o destino. No navegador, compare a mensagem e o identificador. A conexão com o GitHub pode ser feita depois de vários commits locais.
5. Inclua na raiz um `.gitignore` com os padrões abaixo. O Git deve conservar os scripts Gradle, o JAR do Wrapper, o código Kotlin e os testes. Fotos pessoais e documentos privados da sessão permanecem no aparelho ou em pasta local separada. Antes de confirmar, abra a lista de arquivos preparada na IDE.

```text
local.properties
.gradle/
build/
.idea/
*.jks
*.keystore
dados-locais/
```

Um projeto Android também pode gerar um arquivo de configuração da assinatura com outro nome. Guarde os dados de acesso à chave fora do código. Uma regra de ignore afeta arquivos que ainda não estão versionados. Faça a seleção pelo nome e pelo conteúdo.

## Leia os três lugares em que existe uma mudança

Na pasta de trabalho está o que você edita. No stage está o que está pronto para entrar no próximo commit. No histórico estão os commits já registrados. **Settings → Version Control → Git → Enable staging area** permite ver duas listas. Mova o arquivo para **Staged**, abra o diff, altere mais uma linha no editor e observe como passa a haver uma versão preparada e uma alteração posterior do mesmo arquivo. Se o Studio usar as caixas de seleção do modo **Commit**, clique no arquivo para verificar as linhas incluídas. **Unstage** tira o arquivo da preparação, preservando a edição.

| O que você quer conferir | No Studio | No Terminal da IDE, opcional |
| --- | --- | --- |
| Arquivos alterados | Commit, arquivos modificados | `git status --short` |
| Edição fora do stage | Diff do arquivo em Unstaged | `git diff` |
| Conteúdo preparado versus último commit | Diff do arquivo em Staged | `git diff --staged` |
| Preparar a ficha pelo nome | Stage de `docs/observacao.md` | `git add docs/observacao.md` |
| Tirar a ficha do stage após o primeiro commit | Unstage | `git restore --staged docs/observacao.md` |
| Registrar a revisão preparada | Commit | `git commit -m "docs: registra o primeiro ensaio"` |
| Ver os últimos commits | Git → Log | `git log -5 --oneline` |
| Enviar a branch que já tem destino | Git → Push | `git push` |

Se `git status --short` mostrar `M ` nas duas colunas como `MM` para o mesmo arquivo, há alteração tanto no stage como fora dele. Abra os dois diffs e escolha a parte que forma uma entrega coerente.

## Revise uma alteração real

Da `main` atualizada, crie **New Branch** `feat/calibracao`. Implemente um teste para uma altura de 80 mm e uma largura independente, rode o teste na margem do editor e leia o diff. Faça commit e **Push**. No GitHub abra um pull request com base `main` e comparação `feat/calibracao`. Mostre as entradas, a altura resultante e qual largura foi usada para verificar as proporções. Em **Files changed**, examine se o motor multiplicou os três eixos pelo mesmo fator e se a exportação GLB converteu milímetros em metros. Uma revisão baseada no que alguém pode reproduzir ajuda mais que um comentário genérico sobre o estilo.

Um colega pode revisar e solicitar uma alteração. Responda com um novo commit na mesma branch. Sozinho, registre sua execução como autorrevisão e use os checks de teste; uma política que exija aprovação de outra pessoa continua dependendo desse revisor. Depois do merge, troque para `main` na IDE e faça **Pull**. Em caso de conflito, o editor de três painéis permite ver as versões e o resultado. Reescreva o resultado para preservar as decisões compatíveis, aplique, execute os testes e só então finalize a integração. Faça primeiro essa prática em uma branch.

A aba **Actions** pode rodar o workflow Android distribuído com a referência. Abra o job, identifique o mesmo commit do PR, encontre a etapa de testes e a de montagem debug. Para investigar uma falha, reproduza o teste pelo Android Studio, leia a primeira asserção e publique a correção em um novo commit. Verifique a câmera e o seletor de arquivos por aparelho ou por teste instrumentado apropriado.

## Exercício de release e correção

1. Defina um contrato pequeno para `1.0.0`: oito capturas, reconstrução por silhuetas, escala por altura conhecida e exportação local. Separe uma versão de demonstração sintética de sua evidência física. Preencha o [registro de captura e validação](modelo-captura-validacao.md) e apure os critérios de aceite.
2. Em uma branch `release/1.0.0`, ajuste `versionName` e um `versionCode` superior ao último distribuído. Atualize a documentação. Rode os testes locais e a sequência **capturar → retomar → reconstruir → visualizar → salvar**. Abra o PR, faça a revisão e anote o commit que entrou em `main`.
3. Parta desse commit, com a pasta de trabalho limpa. Use **Build → Generate Signed Bundle / APK**, selecione APK, módulo `app` e release. Faça um teste de instalação com o APK assinado. Guarde a chave e seus dados de acesso sob controle da equipe. Quem precisa instalar recebe o APK.
4. Em **Git Log** selecione o commit de `main` efetivamente ensaiado e use **New Tag** para criar `v1.0.0`. Pelo diálogo **Push**, envie também a tag. Em **Releases → Draft a new release** no site do GitHub selecione essa tag. Indique o escopo, o aparelho ensaiado, o formato e as unidades, a limitação de cavidades invisíveis e como reproduzir o exemplo. Anexe o APK de release e uma ficha distribuível. Baixe esse anexo no dispositivo de teste e confira instalação e abertura.
5. Simule uma correção compatível, por exemplo um rótulo que dizia “m” para OBJ calibrado em mm. Abra uma branch de correção a partir da linha publicada, corrija a legenda e rode o teste que confere unidade. Use `versionName = "1.0.1"` e `versionCode` maior do que o anterior. Se `main` já incluir uma nova versão incompatível, crie a linha de manutenção a partir de `v1.0.0`, integre a correção a essa linha e depois leve também à principal quando aplicável. Assine com a mesma chave para instalar a atualização sobre a versão anterior. Verifique o progresso da sessão. Faça nova tag e nova release.
6. Confira no histórico que `v1.0.0` e `v1.0.1` apontam para commits diferentes. Em versionamento semântico, o terceiro número identifica correções compatíveis, o segundo acrescenta funcionalidade compatível e o primeiro sinaliza uma mudança incompatível de contrato. Registre qual contrato de arquivos e comportamento sua equipe mantém entre versões.

Para recuperar um erro **já publicado**, a ação **Revert Commit** sobre o commit cria uma nova alteração inversa que pode ser revisada e testada. Não precisa reescrever o histórico da equipe. Se `Push` for rejeitado porque o remoto avançou, examine o **Log** e faça **Fetch** para entender a divergência. Integre a mudança necessária em sua branch, teste e envie de novo. Se uma tag já publicada aponta para a versão anterior, conserve-a e publique uma nova versão identificada.

[Configuração Git na IDE](https://www.jetbrains.com/help/idea/set-up-a-git-repository.html) · [Pull requests na IDE](https://www.jetbrains.com/help/idea/work-with-github-pull-requests.html) · [GitHub Actions](https://docs.github.com/en/actions/get-started/understand-github-actions) · [Assinatura Android](https://developer.android.com/studio/publish/app-signing) · [Releases](https://docs.github.com/en/repositories/releasing-projects-on-github/managing-releases-in-a-repository) · [Versionamento semântico](https://semver.org/lang/pt-BR/)
