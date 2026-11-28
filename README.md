# Robô AR Proto (repo `Mario64`)

Protótipo Android inspirado no [Mario64MR](https://github.com/lucas-martinic/mario64mr) de
Lucas Martinic (o vídeo em que "Mario sai da tela" em mixed reality no Meta Quest), adaptado
para **telefone comum** (sem headset).

> **Aviso**: projeto de fã, sem vínculo com a Nintendo. Este repositório **não contém**
> nenhum arquivo, rom ou asset da Nintendo. O personagem da v0.1 é um **robô original
> (CC0)** gerado por código em `tools/make_robot_glb.py`.

## O que a v0.1 faz

- **Tela inicial** informa se o aparelho tem ARCore (checagem sem pedir permissão).
- **Modo AR** (aparelhos com ARCore): feed da câmera, detecção de plano no chão com
  visualização, toque para posicionar o robô ancorado na superfície, botões
  **Andar / Pular / Girar / Recolocar** e gestos (arrastar/pinçar para mover/escalar).
  - A animação é **procedural** (o GLB não tem animação esquelética): idle com
    "respiração", caminhada com balanço em curvas leves e pulo em parábola.
- **Modo 3D sem câmera**: o mesmo robô sobre um "chão" virtual, com órbita/zoom por
  gesto e os mesmos botões. Funciona em qualquer aparelho, inclusive sem ARCore.
- **Permissão de câmera é pedida apenas quando o usuário entra no modo AR.**
- Se o ARCore não estiver instalado, o app conduz a instalação dos *Google Play
  Services for AR*; se o aparelho não for suportado, oferece o modo 3D.

### Compatibilidade (testada por pesquisa, não por dispositivo)

| Aparelho | ARCore? | O que esperar |
| --- | --- | --- |
| moto g24 (comum) | Sim (lista oficial do Google, com Depth API) | Modo AR deve funcionar |
| moto g24 **Power** (XT2403*, `fogorow_gp`) | **Não está na lista oficial** como modelo separado | O app detecta automaticamente; se o ARCore/Play Services for AR instalar e rodar, o modo AR funciona; caso contrário, modo 3D |
| POCO M5s (`2207117BPG`) | Não encontrado na lista oficial | Mesmo comportamento acima |

## Como gerar o APK

Não é preciso Android Studio: há um workflow **Android APK** no GitHub Actions
(`.github/workflows/android.yml`) que roda a cada push.

1. Abra a aba **Actions** no repositório e clique no run mais recente de *Android APK*.
2. Na seção **Artifacts**, baixe `robo-ar-proto-debug-apk` (APK debug assinado para teste).
3. Instale no aparelho (habilitando "Instalar apps desconhecidos" para o navegador/arquivo).

Build local (com JDK 17):

```bash
./gradlew assembleDebug
# saída: app/build/outputs/apk/debug/app-debug.apk
```

## Como testar (roteiro v0.1)

1. Instale o APK e abra **Robô AR Proto**.
2. Veja o texto de status do ARCore na tela inicial.
3. Toque em **Ver robô em 3D**: orbitar com arraste, zoom com pinça, testar
   Andar/Pular/Girar. Isto já valida o app inteiro em aparelho sem ARCore.
4. Volte e toque em **Abrir modo AR**: conceda a permissão de câmera quando pedida.
5. Aponte para um chão claro/texturizado até desenhar a malha branca; toque nela.
6. Use **Andar** (anda em curva leve), **Pular**, **Girar** (90°), **Recolocar**.
   Arraste o robô com o dedo e faça pinça para mudar o tamanho.

## Roadmap

- v0.2: gravação de vídeo vertical (Kwai/YouTube) via MediaProjection/CameraX —
  só depois de testado no aparelho real.
- v0.3: puxar o personagem de uma "tela virtual" para a mão/mesa (como no vídeo).
- Personagem Mario: **somente** com modelo autorizado; basta trocar o arquivo
  `app/src/main/assets/models/robot.glb` por um GLB autorizado (o app já posiciona
  e anima qualquer GLB; a altura alvo é configurável em
  `robot/RobotFactory.kt → ROBOT_SIZE_METERS`).

## Stack

- Kotlin + Jetpack Compose
- [SceneView 2.3.0](https://github.com/sceneview/sceneview) (Filament + ARCore 1.48)
- minSdk 24, targetSdk/compileSdk 35, JDK 17
- Modelo: GLB original CC0 gerado por `tools/make_robot_glb.py`
  (96 KB, ~1,94 un. de altura, com material PBR e cores por vértice)

## Licenças

- Código deste repositório: sigo a licença do repositório original.
- Personagem robô (`robot.glb` + gerador): **CC0 / domínio público**.
- SceneView/Filament/ARCore: Apache 2.0 / suas respectivas licenças.
