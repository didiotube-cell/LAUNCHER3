# GS Launcher (Android TV / Google TV)

Launcher leve para Android TV: lista os apps instalados de verdade, mostra o logo de cada um,
hora, data e Wi-Fi no topo, e tem a tela **Personalizar**.

## Como gerar o APK (sem instalar nada no PC)
1. Crie um repositório no GitHub e envie **todo o conteúdo** desta pasta (incluindo `.github` e `app`).
2. Abra a aba **Actions** > **Gerar APK**. Ele roda sozinho a cada envio (ou clique em *Run workflow*).
3. Quando terminar (uns 3-5 min), abra a execução e baixe **launcher-apk** em *Artifacts*.
4. Para ter um link direto de download (bom para o app Downloader da TV): crie uma *tag* `v1.0`;
   o APK aparece em **Releases**.

## Instalar na TV
- Pelo app **Downloader** (cole o link do APK da Release), ou
- Por ADB: `adb connect IP_DA_TV` e depois `adb install app-release.apk`.

## Usar
- Setas: navegar. **OK**: abrir o app. **Segurar OK** (ou botão Menu): abrir **Personalizar**.
- **Personalizar**: trocar a imagem do app (arquivo ou URL), remover a imagem, mover o app na lista,
  ligar/desligar a luz ambiente e definir como launcher padrão.

## Launcher padrão
- **Android TV comum (Sony, TCL, Philips, Shield...)**: use "Definir como launcher padrão" ou aperte Home
  e escolha "Sempre".
- **Chromecast com Google TV**: o Google não deixa trocar pelo menu. Opções:
  1. (mais segura) app **Button Mapper**: remapeie o botão Home para abrir "GS Launcher".
  2. (avançada, risco de travar o boot em alguns aparelhos) via ADB:
     `adb shell pm disable-user --user 0 com.google.android.apps.tv.launcherx`
     `adb shell pm disable-user --user 0 com.google.android.tungsten.setupwraith`
     Para desfazer, use `pm enable` nos mesmos dois pacotes.

## Novidades da versão 1.1
- **Fundo por app**: foto (com zoom lento) ou **vídeo em loop, sem limite de tamanho**, tocando atrás quando você passa pelo app.
  Personalizar > Fundo (foto ou vídeo) > arquivo ou link.
- **Descrição por app**: Personalizar > Descrição do app (aparece abaixo do nome).
- **Ocultar app da tela**: Personalizar > Ocultar este app. Para voltar: Personalizar > Apps ocultos.
- **Ícone pulsando** no app selecionado e lista em formato de cápsula, como na foto de referência.
- O APK agora usa chave fixa (`launcher.jks`): atualizações instalam por cima. Se você tinha instalado a versão 1.0,
  desinstale ela uma única vez antes de instalar a 1.1.

## Versão 2.0: novo visual (tudo em português do Brasil)
- Fundo claro em degradê que muda de cor conforme o app selecionado, com marca **GS LAUNCHER**.
- Menu no topo: **Início**, **Configurações** e **Personalizar**; Wi-Fi, data e hora no canto direito.
- Destaque grande: nome do app, descrição, botões **Abrir** e **Adicionar aos favoritos**, e banner enorme (foto ou vídeo).
- Lista de apps com ícones quadrados; o selecionado pulsa. Favoritos ficam na frente.
- **Personalizar**: imagem do ícone, banner (foto ou vídeo, arquivo ou link), descrição, texto pequeno acima do nome,
  ocultar/mostrar apps, mover app, fundo animado ligado/desligado e launcher padrão.
