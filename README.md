# Objeto360

Construa um escâner por silhuetas em Kotlin com oito fotos de uma peça. O aplicativo para Android registra cada ângulo, permite revisar os contornos e calcula a superfície no aparelho. A malha abre em uma prévia interativa e pode ser salva em OBJ, STL ou GLB. Experimente a peça sintética no emulador e depois compare o resultado com uma peça real.

## Baixe o aplicativo

- [Instalar o APK de laboratório em um aparelho com Android 8 ou superior](https://github.com/perabru/objeto360-android/releases/download/v1.0.0/Objeto360-laboratorio.apk)
- [Baixar o ZIP com o projeto, o APK e a peça de exemplo](https://github.com/perabru/objeto360-android/releases/download/v1.0.0/Objeto360-Android-Studio.zip)
- [Acompanhar as aulas na Pixel Academy](https://perabru.github.io/pixel-academy/#curso/scanner-3d-celular-ia)

Para desenvolver com o histórico das aulas, clone este repositório e abra a pasta `objeto360-android/android` no Android Studio.

```shell
git clone https://github.com/perabru/objeto360-android.git
```

## Execute a referência completa

1. No Android Studio, use **Open** e escolha a pasta **android** dentro do projeto clonado ou descompactado. Ela contém o arquivo `settings.gradle.kts`.
2. Sincronize o projeto com JDK 17 e Android SDK 35. Escolha um emulador ou celular com Android 8 ou superior e clique em **Run**.
3. Toque em **Experimentar exemplo**, depois em **Gerar modelo** e **Inspecionar em 3D**. O conjunto sintético padrão usa oito vistas de 192 × 192 pixels e, com grade 40 e tolerância 48, produz 2.252 vértices e 4.500 triângulos.
4. Use **Nova captura** para fotografar sua peça. A permissão de câmera é solicitada nessa experiência. Leia as instruções de alinhamento no guia antes de preparar a sessão.

- [Roteiro do aplicativo, bancada, testes e formatos](android/README.md)
- [Construa a aplicação no Android Studio](docs/construa-no-studio.md)
- [Marcos da construção](docs/marcos.md)
- [Prática de Git e GitHub](docs/git-github.md)
- [Ficha de captura e validação](docs/modelo-captura-validacao.md)

## Navegue pelo histórico do curso

O arquivo separado `objeto360-historico.bundle` contém quatro commits didáticos consecutivos, uma branch `main` e quatro tags. A versão da primeira tela, a versão do motor e a entrega final também estão disponíveis como ZIPs que abrem diretamente no Android Studio pelo diretório `android/` contido em cada um.

Em um terminal Bash ou PowerShell, na pasta do arquivo baixado:

```bash
git clone objeto360-historico.bundle objeto360-historico
git -C objeto360-historico tag --list
git -C objeto360-historico log --oneline --decorate
git -C objeto360-historico switch -c pratica-motor v0.2.0
```

Abra `objeto360-historico/android` no Studio. Para retornar ao projeto completo, execute `git -C objeto360-historico switch main` depois de registrar suas alterações. Uma cópia obtida por ZIP já contém os arquivos do marco escolhido. A cópia obtida pelo bundle permite comparar versões e criar suas próprias branches.

| Tag | Experiência |
| --- | --- |
| `v0.1.0` | Avançar pelas oito posições na primeira tela Kotlin. |
| `v0.2.0` | Rodar a reconstrução sintética pela tela e executar testes do motor. |
| `v0.3.0` | Capturar, revisar, reconstruir e exportar com o aplicativo integrado. |
| `v1.0.0` | Acessar o aplicativo, os guias de bancada e Git e o workflow que executa testes, lint e montagem. |
