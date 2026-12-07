# Objeto360

Construa um escâner por silhuetas em Kotlin com oito fotos de uma peça. O aplicativo para Android registra cada ângulo, permite revisar os contornos e calcula a superfície no aparelho. A malha abre em uma prévia interativa e pode ser salva em OBJ, STL ou GLB. Experimente a peça sintética no emulador e depois compare o resultado com uma peça real.

## Abra diretamente do GitHub no Android Studio

1. Na tela inicial do Android Studio, escolha **Clone Repository** ou **Get from VCS**, conforme a versão. Com outro projeto aberto, use **File → New → Project from Version Control**.
2. Selecione **Git**, cole a URL abaixo em **URL**, escolha a pasta de destino e clique em **Clone**.

   ```text
   https://github.com/perabru/objeto360-android.git
   ```

3. Abra o projeto clonado. No painel **Project**, confira que `settings.gradle.kts`, `gradlew.bat` e a pasta `app/` estão lado a lado na primeira pasta do repositório. O projeto usa o Gradle Wrapper incluído.
4. A primeira sincronização baixa as dependências. Em **Tools → SDK Manager**, confira **Android SDK Platform 35**. Em **Settings → Build, Execution, Deployment → Build Tools → Gradle**, selecione **JDK 17** para o Gradle. Após qualquer ajuste, execute **File → Sync Project with Gradle Files**.
5. Quando a sincronização terminar, selecione **app** e um dispositivo com Android 8 (API 26) ou superior. Clique em **Run ▶**. Na tela do Objeto360, toque em **Experimentar exemplo → Gerar modelo → Inspecionar em 3D**. A peça de demonstração contém **2.252 vértices e 4.500 triângulos**. Para fotografar um objeto, comece por **Nova captura**.

Quem usa o ZIP pode começar pelo passo 3. Extraia todo o arquivo e, em **File → Open**, selecione a pasta que contém `settings.gradle.kts`. [Guia de importação do Android Studio](https://developer.android.com/studio/projects/create-project?hl=pt-br)

## Atualize uma cópia que já estava aberta

O aviso **Android Gradle build script found: android** corresponde à organização antiga, em que o Gradle ficava na subpasta `android/`. A partir da versão `v1.0.1`, a própria pasta clonada é o projeto Gradle.

1. Na janela **Git** do Studio, confira a branch atual e guarde suas edições locais em um commit antes de atualizar. Se quiser conservar sua versão de trabalho exatamente como está, clone o projeto em outra pasta seguindo os passos acima.
2. Na sua cópia Git com a área de trabalho limpa, abra o **Terminal** e execute:

   ```shell
   git switch main
   git pull --ff-only origin main
   ```

   Se o Git indicar que o histórico local divergiu ou se a cópia veio de um ZIP, use a opção de clonagem em outra pasta. Sua pasta anterior continua disponível para consultar e transferir as edições.
3. Feche o projeto em **File → Close Project**, escolha **Open** e selecione a pasta atualizada que contém `settings.gradle.kts`. Se o Studio ainda exibir o projeto como uma pasta comum, localize o `build.gradle.kts` da raiz no painel **Project** e use **Link Gradle Project** quando essa ação estiver disponível. Execute **Sync Project with Gradle Files** e selecione **app**.

## Downloads e material do curso

- [Baixar o projeto pronto para Android Studio em ZIP](https://github.com/perabru/objeto360-android/releases/download/v1.0.1/Objeto360-Android-Studio.zip)
- [Instalar o APK de laboratório em um aparelho com Android 8 ou superior](https://github.com/perabru/objeto360-android/releases/download/v1.0.1/Objeto360-laboratorio.apk)
- [Acompanhar as aulas na Pixel Academy](https://perabru.github.io/pixel-academy/#curso/scanner-3d-celular-ia)
- [Roteiro do aplicativo, bancada, testes e formatos](docs/aplicativo.md)
- [Construa a aplicação no Android Studio](docs/construa-no-studio.md)
- [Marcos da construção](docs/marcos.md)
- [Prática de Git e GitHub](docs/git-github.md)
- [Ficha de captura e validação](docs/modelo-captura-validacao.md)

## Consulte os marcos das aulas

As quatro primeiras versões preservam o código e a organização de pastas usados nas aulas. Para examinar uma delas enquanto mantém aberta a versão atual, execute estes comandos no terminal da raiz do clone:

```shell
git tag --list
git worktree add --detach ../objeto360-motor v0.2.0
```

Para esse marco antigo, abra `../objeto360-motor/android` em outra janela do Android Studio. No projeto atual, continue trabalhando na raiz do clone. O arquivo histórico original `objeto360-historico.bundle`, distribuído com o curso, também usa `android/` e contém as quatro primeiras tags.

| Tag | Experiência |
| --- | --- |
| `v0.1.0` | Avançar pelas oito posições na primeira tela Kotlin. |
| `v0.2.0` | Rodar a reconstrução sintética pela tela e executar testes do motor. |
| `v0.3.0` | Capturar, revisar, reconstruir e exportar com o aplicativo integrado. |
| `v1.0.0` | Acessar o aplicativo, os guias de bancada e Git e o workflow que executa testes, lint e montagem. |
| `v1.0.1` | Clonar o repositório e abrir o projeto Gradle diretamente na raiz. |
