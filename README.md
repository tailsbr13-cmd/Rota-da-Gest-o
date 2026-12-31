# ROTA DA GESTÃO

**Sua estrada, suas conquistas.**

Aplicativo Android de gestão para caminhoneiros autônomos e pequenas frotas. Ele mostra quanto você recebeu, quanto gastou e quanto realmente sobrou em cada mês. Funciona **offline**: só o cálculo opcional de rota pela estrada usa internet.

![Ícones](docs/visao-geral-icones.png)

## Como baixar o APK

1. Abra a aba **Releases** deste repositório (à direita na página inicial do GitHub, ou em `/releases`).
2. Na versão mais recente, toque no arquivo **`RotaDaGestao-buildN.apk`**.
3. No celular, abra o arquivo baixado e permita "instalar apps desta fonte" quando o Android pedir.

Cada envio de código para a branch `main` gera um APK novo sozinho. Veja [PASSO-A-PASSO-APK.md](PASSO-A-PASSO-APK.md).

## Funcionalidades

| Área | O que faz |
|---|---|
| **Início** | Resultado operacional, receita bruta, recebido, pendente, combustível (com média km/L), manutenção, pedágios, outras despesas, km e nº de viagens. Gráficos de receitas x despesas, evolução de 6 meses, distribuição das despesas e comparação entre caminhões. Filtros: mês atual, mês anterior, ano, período personalizado, caminhão ou frota inteira. |
| **Viagens** | Cadastro rápido de trecho (carregado ou vazio), km **manual**, por **hodômetro** ou por **GPS** (estimativa separada, revisada antes de salvar), valor por km, situação do frete (pendente, recebido ou parcial), ida e volta cadastradas separadamente e ligadas como uma operação. |
| **Pedágios** | "Teve pedágio?" no cadastro da viagem: de 1 a 4 ou mais pedágios, cada um com o seu valor e salvo separado. O total aparece na hora e entra no resultado da viagem e nos relatórios, sem duplicar em Despesas. Remover pedidos com valores pede confirmação. |
| **Rota pela estrada** | No modo "GPS / rota", calcula a distância entre a origem e o destino (serviço OSRM). A barra de progresso segue as 5 etapas reais, com tempo limite, nova tentativa, rotas salvas no aparelho e erros explicados. A tela não trava, e você confirma ou ajusta a km. Também dá para medir a distância pelo GPS durante a viagem. |
| **Cidades (autocomplete)** | Origem e destino com sugestões a partir de 2 letras: 5.571 municípios do IBGE de todas as UFs, embutidos no app e **sem internet**. A busca ignora acentos e maiúsculas, mostra "Cidade - UF" e coloca primeiro as cidades que você já usou e depois as mais populosas. Um toque escolhe a cidade, que é gravada com nome, UF e código IBGE (inclui latitude e longitude para futuros cálculos de rota). |
| **Abastecimentos** | Avulsos ou dentro da viagem, sem contar duas vezes. Preço/litro ou total calculado automaticamente. Média km/L pelo método **tanque cheio a tanque cheio**. Sem dados suficientes, nenhuma média é mostrada. |
| **Despesas** | 15 categorias, ligadas a caminhão e/ou viagem ou independentes, forma de pagamento e despesas **pessoais separadas** do custo do caminhão. |
| **Manutenção** | Tipo, serviço, oficina, valor, km e próxima manutenção (data ou km), com alerta visual quando vence. |
| **Recorrentes** | Seguro, rastreador e parcelas lançados automaticamente todo mês. Podem ser pausados e editados, e um índice único no banco impede duplicar lançamentos. |
| **Relatórios** | Qualquer mês ou ano, por caminhão ou consolidado. Histórico de 12 meses e **PDF** com gráficos, compartilhável pelo WhatsApp, e-mail etc. |
| **Fechamento mensal** | Todo dia 1º, notificação local com o resumo do mês anterior. Ao tocar nela, o relatório do mês abre. Se um lançamento antigo for alterado, o relatório indica "alterado após o fechamento" e mostra o valor original e o atualizado. |
| **Proteção de dados** | Cada registro é gravado no banco do aparelho ao salvar. O **backup automático** vai para uma pasta escolhida por você (seletor do Android), depois de cada alteração, todos os dias e antes de atualizar, guardando os 15 últimos dias. Com o app vazio, a tela inicial oferece **restaurar**. Toda restauração confere a integridade e pede confirmação. |
| **Atualizações** | Consulta o **GitHub Releases** a cada 12 h e avisa com a notificação "VER ATUALIZAÇÃO" ou com um aviso dentro do app. A tela mostra versão, data, novidades e tamanho. O download tem progresso e pode ser cancelado. Antes de chamar o instalador do Android, o app confere **SHA-256**, **assinatura digital**, pacote e versão (sem downgrade). Depois de atualizar, confere a integridade do banco e se nenhum registro sumiu. |
| **Central de Suporte** | Assunto (sugestão ou problema), descrição e imagem opcional da galeria (JPG/PNG até 10 MB, com prévia, troca e remoção). O envio vai para jadentailsbr@gmail.com por um serviço na conta Google do dono ([suporte/](suporte/LEIA-ME.md)), e "sucesso" só aparece com a confirmação do serviço. Sem o serviço configurado, abre o app de e-mail já preenchido. Cada chamado tem identificador único e histórico com nova tentativa. |
| **Ajustes** | Caminhões, tema (escuro, claro ou do sistema), notificações, **backup e restauração** (JSON com verificação SHA-256 e de integridade antes de restaurar), privacidade e versão. |

## Regras financeiras

- **Receita bruta** é a soma dos fretes contratados com saída no período.
- **Receita recebida** é o dinheiro que efetivamente entrou no período, pela data do recebimento.
- **Resultado operacional** = recebido − (custos diretos + despesas operacionais). Frete pendente **nunca** conta como dinheiro em caixa.
- **Resultado com fretes contratados** aparece separado, para analisar a operação mesmo com pagamentos pendentes.
- Os relatórios individuais **não misturam** caminhões. Despesas sem caminhão entram apenas no consolidado da frota.
- Dinheiro é guardado em **centavos (inteiro)**, então não há erro de arredondamento.

O exemplo do briefing está nos testes: fretes de R$ 18.500 menos R$ 3.500 de combustível, R$ 700 de pedágios, R$ 1.500 de manutenção e R$ 500 de outras despesas dá **R$ 12.300**.

## Decisões técnicas

- **Kotlin + Jetpack Compose (Material 3)**: nativo, estável e o padrão atual do Android, pronto para a Play Store.
- **Room (SQLite)**: banco local confiável, com chaves estrangeiras (excluir um caminhão remove o histórico dele).
- **WorkManager**: tarefa local a cada 6 h que gera as recorrências e o fechamento. Não depende de servidor, e se o celular estiver desligado no dia 1º a notificação sai na próxima execução.
- **GPS** em serviço de primeiro plano (`foregroundServiceType=location`), com filtro de precisão e de saltos impossíveis.
- **Gráficos e PDF** desenhados pelo próprio app (Canvas e `PdfDocument`), sem bibliotecas externas e sem internet.
- **Camadas:** `domain/` (regras e cálculos puros, testáveis), `data/` (Room, repositório, backup), `ui/` (telas), `work/` (notificações, GPS), `util/` (PDF).
- **Municípios:** `app/src/main/assets/municipios.csv`, a partir de [kelvins/municipios-brasileiros](https://github.com/kelvins/municipios-brasileiros) (MIT), com estimativas de população do IBGE via [rfsaldanha/brpop](https://github.com/rfsaldanha/brpop) (MIT), usadas para ordenar as sugestões.
- **Banco v3:** as migrações 1→2 (UF e código IBGE nas viagens) e 2→3 (tabela `tolls`, um registro por pedágio) não apagam nada. Um teste no CI confere o SQL das migrações contra o esquema gerado pelo Room.
- **Rotas:** [OSRM](https://project-osrm.org) público (`router.project-osrm.org`). Esse servidor é gratuito e de uso leve, sem garantia de disponibilidade. Para publicar em escala, troque `RouteService.BASE_URL` por um servidor próprio ou por um serviço com chave (por exemplo, OpenRouteService).
- minSdk 26 (Android 8.0), targetSdk 36 (Android 16, exigido pela Play desde 31/08/2026).

## Testes

`app/src/test/.../domain` tem 44 testes de JVM e 5 de banco real (Robolectric): cálculos: resultado operacional, pendentes x recebidos, recebimento em outro mês, caminhões separados, despesa pessoal, ida/volta vazia e carregada, valor por km, divisão por zero, hodômetro, abastecimento sem duplicar, média km/L (tanque cheio, parcial no meio, dados insuficientes, por caminhão e por período), formatação e leitura de R$, datas, recorrências (sem duplicar, último dia do mês, pausadas) e busca de cidades (base completa, acentos, mínimo de 2 letras, filtro por UF, cidades já usadas primeiro). Eles rodam automaticamente no GitHub antes de gerar o APK.

```
./gradlew testDebugUnitTest assembleDebug
```

## Atualização automática (como funciona por trás)

- `versionCode` = número da compilação no GitHub (`GITHUB_RUN_NUMBER`), que só aumenta. `applicationId` é fixo (`br.com.rotadagestao`).
- A cada compilação, o CI anexa à release o APK e o `update.json` (versão, SHA-256, tamanho, minSdk e novidades de `RELEASE_NOTES.md`). Para publicar uma versão nova, basta editar `versionName` e `RELEASE_NOTES.md` e enviar para a `main`.
- Testes de migração com SQLite real (Robolectric): o CI cria bancos nos formatos v1 e v2 com dados, abre com a versão atual e confere que nada se perdeu. Também testa o backup completo, de ida e volta, e um arquivo adulterado.
- Para a Play Store, compile com `RG_PLAY_STORE=true`: o atualizador fica desligado, porque a loja não permite autoatualização.

## Publicação na Play Store

O passo a passo completo, com os textos da loja, a segurança dos dados, a declaração do GPS e o teste fechado, está em **[PUBLICAR-NA-PLAY.md](PUBLICAR-NA-PLAY.md)**.

O projeto tem duas versões (`productFlavors`):
- **play:** vai para a Play Store como `.aab` assinado. Não tem autoatualização nem a permissão `REQUEST_INSTALL_PACKAGES`.
- **github:** o APK de testes da aba Releases, com o atualizador.

Comandos: `./gradlew bundlePlayRelease` (loja) e `./gradlew assembleGithubDebug` (testes).

### Antes (histórico)

Veja a parte 3 de [PASSO-A-PASSO-APK.md](PASSO-A-PASSO-APK.md).

> **Atenção à marca:** a logo mostra o emblema da Volkswagen. Para publicar na Play Store, confirme que você pode usar a marca. Marcas de terceiros no ícone podem levar o Google a recusar o app.
