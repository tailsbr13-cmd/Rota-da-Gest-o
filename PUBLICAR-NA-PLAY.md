# Publicar o Rota da Gestão na Google Play

Este guia reúne tudo o que o Play Console vai pedir, com os textos já prontos para copiar.
O projeto já está tecnicamente pronto para a loja (ver "O que já foi feito no app"). O que falta depende da sua conta.

---

## O que já foi feito no app (versão 1.5.0)

| Exigência da Play | Situação |
|---|---|
| Alvo Android 16 (API 36), obrigatório para apps novos desde 31/08/2026 | ✅ `targetSdk = 36` |
| Arquivo **.aab** assinado com chave de envio | ✅ Gerado pelo GitHub em cada compilação (aba **Actions › Artifacts › RotaDaGestao-PlayStore-AAB**) |
| Sem autoatualização e sem permissão `REQUEST_INSTALL_PACKAGES` | ✅ Versão **play** separada da versão **github** de testes |
| Versão final otimizada (R8), com proteção dos nomes gravados no banco e nos backups | ✅ Compilada e testada pelo GitHub a cada envio |
| Arquivo `mapping.txt` para relatórios de erro legíveis | ✅ Junto com o .aab |
| Política de privacidade em link público | ✅ `docs/privacidade/` (ative o GitHub Pages, ver passo 2) |
| Sem anúncios, sem login, sem rastreamento | ✅ |

**Versões do app:**
- `play`: a que vai para a loja. As atualizações chegam pela Play.
- `github`: o APK de testes de sempre (aba Releases), com o atualizador automático.

> As duas usam o mesmo identificador (`br.com.rotadagestao`), mas chaves de assinatura diferentes. Quem estiver com o APK do GitHub precisa **fazer backup, desinstalar, instalar pela Play e restaurar o backup** (Ajustes › Backup e restauração).

---

## Passo 1: cadastrar a chave de envio no GitHub (uma vez)

Você recebeu do Claude o arquivo `CHAVE-DE-ENVIO-PLAY-STORE.txt`, com as instruções, a senha e o conteúdo `RG_KEYSTORE_BASE64.txt`.

GitHub › **Settings › Secrets and variables › Actions › aba Secrets › New repository secret**. Crie os 4 secrets:

| Nome | Valor |
|---|---|
| `RG_KEYSTORE_BASE64` | conteúdo inteiro de `RG_KEYSTORE_BASE64.txt` |
| `RG_KEYSTORE_PASSWORD` | a senha |
| `RG_KEY_ALIAS` | `rota-upload` |
| `RG_KEY_PASSWORD` | a senha |

Depois: **Actions › Gerar APK › Run workflow**. Em **Artifacts › RotaDaGestao-PlayStore-AAB** vai aparecer `RotaDaGestao-playstore-buildN.aab`, já assinado. Sem os secrets, o arquivo sai como `...-SEM-ASSINATURA.aab`, que serve só para conferir a compilação.

**Guarde o `.jks` e a senha** em dois lugares seguros. Não coloque no repositório.

## Passo 2: publicar a política de privacidade (GitHub Pages)

GitHub › **Settings › Pages** › Source: **Deploy from a branch** › Branch: **main** e pasta **/docs** › **Save**.

Em 1 ou 2 minutos, estes links ficam no ar:
- Política: **https://tailsbr13-cmd.github.io/Rota-da-Gest-o/privacidade/**
- Site do app: **https://tailsbr13-cmd.github.io/Rota-da-Gest-o/**

## Passo 3: criar o app no Play Console

1. **Criar app** › Nome: `Rota da Gestão` › Idioma padrão: **Português (Brasil)** › **App** › **Pago** › aceite as declarações.
   - O Rota da Gestão é de **compra única**: o motorista paga uma vez na Play Store e usa para sempre. Não há assinatura nem compra dentro do app.
   - **Atenção:** escolha **Pago** já na criação. Um app publicado como gratuito **não pode virar pago** depois. O contrário (pago virar gratuito) é possível.
   - Para vender, a Play exige um **perfil de pagamentos** (conta de comerciante) ligado à conta de desenvolvedor: **Configuração › Perfil de pagamentos**. Tenha em mãos os dados bancários para receber.
   - O preço é definido em **Monetização › Preço do app**. Ele pode ser alterado depois sem nova versão.
2. **Configuração › Integridade do app › Assinatura de apps do Google Play**: aceite (padrão). O Google guarda a chave principal, e você só usa a chave de envio.

## Passo 4: conteúdo do app (Política › Conteúdo do app)

| Seção | Resposta |
|---|---|
| Política de privacidade | `https://tailsbr13-cmd.github.io/Rota-da-Gest-o/privacidade/` |
| Acesso ao app | **Todas as funcionalidades estão disponíveis sem acesso especial** (não há login) |
| Anúncios | **Não**, o app não contém anúncios |
| Classificação do conteúdo | Categoria **Utilidades, produtividade, comunicação ou outros**. Responda **Não** para violência, conteúdo sexual, linguagem, drogas, jogos de azar. Usuários interagem entre si? **Não**. Compartilha localização com outros usuários? **Não**. Compras digitais dentro do app? **Não** (o app é pago na loja, sem compras dentro dele). |
| Público-alvo | **18 anos ou mais** |
| App de notícias | Não |
| Apps governamentais | Não |
| Recursos financeiros | O app é um **controle de gastos e receitas**. Não oferece empréstimo, pagamento, investimento nem banco. Se houver a opção "gerenciamento de finanças pessoais/orçamento", escolha essa. Caso contrário, "Meu app não oferece recursos financeiros". |
| Saúde | Não |

### Segurança dos dados (Data safety)

- O app coleta ou compartilha dados? **Sim**
- Dados criptografados em trânsito? **Sim** (HTTPS)
- Como pedir exclusão? **Por e-mail: jadentailsbr@gmail.com** (o app não tem contas)

| Tipo de dado | Coletado | Compartilhado | Opcional | Finalidade | Observação |
|---|---|---|---|---|---|
| Mensagens › Outras mensagens no app | Sim | Não | Sim | Suporte ao app / Comunicação com o desenvolvedor | Texto do chamado da Central de Suporte |
| Fotos e vídeos › Fotos | Sim | Não | Sim | Suporte ao app | Imagem anexada ao chamado, se o usuário quiser |
| Informações e desempenho do app › Outras informações de desempenho | Sim | Não | Sim | Suporte ao app | Versão do app, modelo do celular e versão do Android no chamado |
| Localização › Localização aproximada | Sim (processada de forma temporária) | Sim | Sim | Funcionalidade do app | Coordenadas das **cidades** de origem e destino, enviadas ao serviço OSRM ao tocar em "Calcular rota" |

Não declare: dados financeiros (ficam só no aparelho), localização precisa (o GPS é processado no aparelho e não é enviado), contatos, identificadores, histórico.

> O envio por Google Apps Script é feito por um **prestador de serviço** (Google) em nome do desenvolvedor, e por isso conta como "coleta", não "compartilhamento". O OSRM é um serviço de terceiros, por isso a localização aproximada aparece como "compartilhada". Na dúvida, mantenha como está: declarar a mais é permitido, declarar a menos não.

### Permissões de serviço em primeiro plano (Foreground service)

O Play Console vai pedir a declaração do tipo **location**:

- **Recurso:** "Medição da distância da viagem pelo GPS"
- **Descrição para copiar:**
  > O motorista escolhe medir a quilometragem de uma viagem pelo GPS. Enquanto a medição está ativa, o serviço em primeiro plano do tipo localização soma a distância percorrida mesmo com a tela desligada ou com outro app aberto (por exemplo, o navegador). Uma notificação fixa mostra a distância em tempo real e o motorista pode parar a qualquer momento. A localização é processada somente no aparelho e não é enviada a nenhum servidor.
- **Vídeo (obrigatório):** grave a tela do celular (30 a 60 s) mostrando: Viagens › Nova viagem › Quilometragem **GPS / rota** › "Iniciar" na medição › a notificação "Medindo a viagem pelo GPS" aparecendo › "Parar". Suba no YouTube como **não listado** e cole o link.

O app **não** usa localização em segundo plano (`ACCESS_BACKGROUND_LOCATION`), então não é preciso preencher a declaração de localização em segundo plano.

## Passo 5: página da loja (Crescimento › Presença na loja › Página principal)

**Nome do app (até 30):**
```
Rota da Gestão
```

**Descrição curta (até 80):**
```
Fretes, combustível, pedágios e despesas do caminhão. Veja quanto sobrou no mês.
```

**Descrição completa (até 4.000):**
```
Rota da Gestão é o controle financeiro do caminhoneiro autônomo e de pequenas frotas. Registre viagens, fretes, abastecimentos, pedágios, despesas e manutenções e saiba exatamente quanto recebeu, quanto gastou e quanto realmente sobrou no fim do mês.

FUNCIONA SEM INTERNET
Todos os cadastros, cálculos e relatórios funcionam offline. Seus dados ficam no seu celular.

VIAGENS E FRETES
• Ida e volta cadastradas separadamente e ligadas como uma operação
• Viagem carregada ou vazia
• Quilometragem manual, por hodômetro ou pelo GPS
• Valor do frete por km calculado na hora
• Frete pendente, recebido ou recebido parcialmente
• Sugestões de cidades de todo o Brasil enquanto você digita (funciona offline)
• Distância pela estrada entre origem e destino

COMBUSTÍVEL E PEDÁGIOS
• Abastecimentos com litros, preço e posto
• Média de consumo em km/L calculada de tanque cheio a tanque cheio
• Vários pedágios por viagem, com total automático

DESPESAS E MANUTENÇÃO
• 15 categorias: pedágio, alimentação, pneus, seguro, IPVA, parcelas e mais
• Despesas pessoais separadas do custo do caminhão
• Manutenções com oficina, km e aviso da próxima revisão
• Despesas mensais fixas lançadas automaticamente

RESULTADO DE VERDADE
• Resultado operacional pelo dinheiro que realmente entrou, sem confundir faturamento com lucro
• Painel com gráficos: receitas x despesas, evolução mensal e onde o dinheiro está indo
• Comparação entre caminhões
• Fechamento automático todo dia 1º, com notificação
• Relatório em PDF para compartilhar pelo WhatsApp ou e-mail

VÁRIOS CAMINHÕES
Cada caminhão tem histórico e resultados próprios, e também há o consolidado da frota.

SEUS DADOS PROTEGIDOS
• Backup automático em uma pasta escolhida por você
• Restauração com verificação de integridade
• Atualizações nunca apagam seus registros

Rota da Gestão. Sua estrada, suas conquistas.
```

**Categoria:** Negócios · **E-mail de contato:** jadentailsbr@gmail.com · **Site:** https://tailsbr13-cmd.github.io/Rota-da-Gest-o/

**Imagens:**
| Item | Arquivo |
|---|---|
| Ícone 512×512 | `docs/icone-play-store-512.png` |
| Gráfico de recursos 1024×500 | `docs/feature-graphic-1024x500.png` |
| Capturas de tela do celular (mín. 2, recomendado 4 a 8) | Tire no celular, com dados de exemplo: Início, Nova viagem, Detalhe da viagem, Relatórios, Abastecimentos |

> ⚠️ **Marca Volkswagen:** o ícone e a logo mostram o emblema da VW. Isso pode levar a recusa ou a reclamação de marca. Recomendado: usar uma versão do caminhão **sem o emblema** antes de enviar.

## Passo 6: teste fechado (obrigatório para conta pessoal nova)

Contas pessoais criadas depois de 13/11/2023 precisam de um **teste fechado com pelo menos 12 testadores inscritos por 14 dias seguidos** antes de liberar a produção. O teste interno não conta.

1. **Testar e lançar › Teste › Teste fechado › Criar faixa** › adicione uma lista de e-mails (12 ou mais, recomendado 15 a 20, porque alguns desistem).
2. **Criar versão** › envie `RotaDaGestao-playstore-buildN.aab` e cole o conteúdo de `RELEASE_NOTES.md` nas notas.
3. Envie o **link de participação** para os testadores. Cada um precisa aceitar pelo link e instalar pela Play.
4. Depois de 14 dias com 12 ou mais inscritos: **Painel › Solicitar acesso à produção**.

> **App pago no teste fechado:** para os testadores não precisarem pagar, cadastre os mesmos e-mails também em **Configuração › Teste de licença**. Confira no Play Console como a compra aparece para eles antes de enviar o convite.

## Passo 7: novas versões

1. Altere `versionName` em `app/build.gradle.kts` e o texto de `RELEASE_NOTES.md`.
2. Envie para a `main`. O GitHub gera o .aab com `versionCode` maior automaticamente.
3. No Play Console: **Criar nova versão** › envie o .aab › suba também o `mapping.txt` (Explorador de app bundle › Downloads › Arquivo de desofuscação), se pedir.

## O que ainda vai mudar (depois da conta criada)

- **Verificação de licença** (Play Integrity + servidor no Google Cloud) para impedir cópias do APK fora da loja: valida na primeira abertura e depois revalida em silêncio, sem nunca bloquear por falta de internet e sem apagar dados. Na compra única, o servidor confere se a conta Google **comprou o app** (`LICENSED`).
- Não há assinaturas nem a biblioteca de cobrança (Google Play Billing): a compra é feita na própria página da loja.
