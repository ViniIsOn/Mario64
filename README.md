# Robô AR Proto (repo `Mario64`)

Protótipo Android inspirado no [Mario64MR](https://github.com/lucas-martinic/mario64mr) de
Lucas Martinic (o vídeo em que "Mario sai da tela" em mixed reality no Meta Quest), adaptado
para **telefone comum** (sem headset).

> **Aviso**: projeto de fã, sem vínculo com a Nintendo. Este repositório **não contém**
> nenhum arquivo, ROM ou asset da Nintendo. O personagem padrão é um **robô original
> (CC0)** gerado por código em `tools/make_robot_glb.py` (validado com o glTF-Validator
> oficial do Khronos: 0 erros, 0 avisos).

## Novidades da v0.3.0 (build CI verde; testes do usuário pendentes)

1. **Erro ENOENT resolvido (causa confirmada no código)**: o `ModelLoader` do SceneView
   resolve texturas externas relativas à pasta do modelo e **lança exceção** quando
   falta um arquivo (`File(file.parent, resourceFile).readBuffer()`). O GLB convertido
   do usuário referencia texturas externas (ex.: `mario_overalls_button.png`) que não
   foram importadas. Agora o app: (a) lista os arquivos externos que o GLB/glTF
   referencia (`images[]`/`buffers[]` do JSON interno); (b) avisa exatamente quais
   faltam antes/depois de importar; (c) usa um resolutor que **não quebra** — o
   personagem aparece sem as texturas ausentes, com aviso na tela; (d) ao importar um
   **ZIP**, extrai modelo + texturas + .bin juntos, preservando caminhos relativos.
2. **Importação por ZIP (segura e local)**: seletor de arquivos do Android aceita
   GLB, glTF e ZIP. Extração com bloqueio de path traversal (`../`), limites
   (500 arquivos, 150 MB totais, 100 MB por arquivo), ignora `__MACOSX`/ocultos.
   Se o ZIP tiver vários modelos, um seletor permite escolher; se não houver
   GLB/glTF, o erro lista o que havia no ZIP. FBX é **detectado e explicado como
   não suportado** (Filament renderiza apenas glTF 2.0) — a alternativa prática é
   converter para GLB com texturas embutidas (Blender/FBX2glTF no PC).
3. **Prévia 3D antes do AR**: o modo "Prévia 3D" (sem câmera) mostra o personagem
   importado com órbita/zoom, nome do modelo, animações detectadas e botão
   "Usar em AR". Compare a prévia do app (Filament) com a prévia do site de
   conversão: se divergirem, o problema é do conversor/visualizador do site.
4. **Interface**: textos trocados de "robô" para "personagem"/"modelo importado",
   badges de modo mantidos ("AR • ARCore ativo" x "Prévia 3D • modo alternativo
   (sem ARCore)").
5. **Câmera escura**: mantida a escolha de configuração com FPS ≤ 30 (mais luz por
   quadro) e exibição do FPS escolhido. Redação corrigida: o ARCore **usa** exposição
   automática, mas com prioridades de rastreamento; a API pública não expõe controle
   manual de exposição, e a alavanca disponível é a configuração de câmera. O usuário
   deve comparar com o app de câmera comum **num local bem iluminado e com a lente
   livre** (a captura anterior tinha dedos sobre a câmera).

## v0.2.0

1. **Câmera escura (mitigação)**: o modo AR agora escolhe, entre as configurações que o
   ARCore oferece, uma com **até 30 fps** (tempo de exposição maior → imagem mais clara).
   O ARCore não expõe controle manual de exposição — o app de câmera comum usa fusão
   computacional e exposições mais longas que o ARCore não permite. O fps escolhido
   aparece na tela (ex.: "Câmera AR: 30–30 fps • 1024×768").
2. **Modo em uso sempre visível**: chip "AR • ARCore ativo" na tela de AR e
   "3D • modo alternativo (sem ARCore)" no visualizador. A tela inicial também mostra
   o resultado da checagem do ARCore.
3. **Toque com diagnóstico**: se você toca sem plano detectado, aparece
   "Nenhum plano naquele ponto…" em vez de falhar silenciosamente; ao posicionar,
   confirma "Robô posicionado ✓". Se o carregamento do modelo falhar, mostra o erro.
4. **Iluminação do personagem corrigida**: luz direta forte (`mainLightNode`,
   120k) — em v0.1 o robô podia aparecer quase preto sobre o fundo escuro.
   Tamanho padrão maior (0,45–0,5 m; ajustável por pinça).
5. **Importação de modelo local (GLB/glTF)**: botão na tela inicial abre o seletor de
   arquivos; o modelo é copiado para o armazenamento **privado do app** e usado nos
   dois modos. O app **não tem permissão de internet** — nada sai do celular.
   A tela inicial mostra o que o modelo contém: formato, tamanho, malhas, texturas e
   **nomes das animações glTF** (parsing do JSON interno do glTF, sem engine).
6. **Animações glTF reais**: se o modelo importado tiver clipes com nomes
   reconhecíveis (idle/stand/walk/run/jump/hop…), os botões Andar/Pular tocam os
   clipes do modelo; se não tiver, continua a animação procedural do robô.
   **Não prometemos que qualquer modelo vai andar/pular** — o app mostra se achou
   clipes ou não.

## O que a v0.1 já fazia

- **Modo AR** (aparelhos com ARCore): feed da câmera, detecção de plano no chão com
  visualização, toque para posicionar, botões Andar/Pular/Girar/Recolocar, gestos
  arrastar/pinçar. Animação procedural quando o GLB não tem clipes.
- **Modo 3D sem câmera** para qualquer aparelho, com os mesmos controles.
- **Permissão de câmera pedida apenas ao entrar no modo AR**; fluxo oficial de
  instalação dos *Google Play Services for AR* quando necessário.

### Compatibilidade (por pesquisa, não por dispositivo)

| Aparelho | ARCore? | O que esperar |
| --- | --- | --- |
| moto g24 (comum) | Sim (lista oficial do Google, com Depth API) | Modo AR deve funcionar |
| moto g24 **Power** (XT2403*, `fogorow_gp`) | **Não está na lista oficial** como modelo separado | O app detecta automaticamente; se rodar ARCore, modo AR; caso contrário, modo 3D |
| POCO M5s (`2207117BPG`) | Não encontrado na lista oficial | Mesmo comportamento acima |

## Como gerar o APK

Workflow **Android APK** no GitHub Actions (`.github/workflows/android.yml`), roda a cada
push. Baixe o artifact `robo-ar-proto-debug-apk` da execução mais recente.
Build local (JDK 17): `./gradlew assembleDebug`.

## Roteiro de teste no Moto G24 Power (v0.3.0)

1. Instale o APK v0.3.0 e confira a tela inicial.
2. Importe o **ZIP** do modelo (não só o GLB): o app extrai modelo + texturas juntos.
   Se aparecer aviso de texturas ausentes, a lista diz exatamente quais faltam.
3. Abra a **Prévia 3D**: gire/amplie e veja se o personagem está inteiro e com
   texturas. Compare com a prévia do site de conversão — diferenças apontam para o
   conversor, não para o app. Me diga o que aparecer (ou me envie o GLB anexado aqui
   para eu analisar a deformação).
4. **Usar em AR** (botão na prévia) ou "Abrir modo AR": veja o chip
   "AR • ARCore ativo" e "Câmera AR: …fps".
5. **Câmera escura**: teste num local bem iluminado, lente livre, e compare com o
   app de câmera comum. Me diga se melhorou em relação à v0.2.0.
6. Toque no chão: o personagem deve aparecer mesmo se faltar textura (com aviso).
   As mensagens diferenciam "sem plano" x "falha ao criar".

## Sobre o modelo do Mario (direitos)

- O modelo permanece **apenas no seu celular** (armazenamento privado do app).
- **Não** o envie para este repositório público, **não** inclua em APK/release pública
  e não compartilhe o APK gerado com ele embutido. Personagens da Nintendo são
  propriedade da Nintendo; uso privado é sua responsabilidade, redistribuição não é
  permitida sem autorização.
- O repositório continua contendo só o robô CC0.

## Roadmap

- v0.3: gravação de vídeo vertical (Kwai/YouTube) — só depois de testada no aparelho.
- v0.4: puxar o personagem de uma "tela virtual" (como no vídeo do Mario64MR).

## Stack

- Kotlin + Jetpack Compose
- [SceneView 2.3.0](https://github.com/sceneview/sceneview) (Filament + ARCore 1.48)
- minSdk 24, targetSdk/compileSdk 35, JDK 17
