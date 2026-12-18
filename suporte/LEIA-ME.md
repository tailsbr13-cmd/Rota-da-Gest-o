# Central de Suporte: ativar o envio automático (uma vez só, cerca de 5 minutos)

O app envia cada chamado para um pequeno serviço que roda **na sua conta Google** (Google Apps Script). Esse serviço manda o e-mail para **jadentailsbr@gmail.com**, com a imagem anexada. Não há senha nem chave dentro do app.

Enquanto o serviço não estiver ativo, o app usa a alternativa: abre o app de e-mail do celular com tudo preenchido.

## 1. Criar o serviço

1. No computador, entre em **https://script.google.com** com a conta **jadentailsbr@gmail.com**.
2. Clique em **Novo projeto**.
3. Apague o texto que aparece e cole todo o conteúdo do arquivo [`Code.gs`](Code.gs) desta pasta.
4. Clique no nome "Projeto sem título" e renomeie para **Rota da Gestão - Suporte**. Salve (ícone de disquete).

## 2. Publicar

1. Clique em **Implantar** › **Nova implantação**.
2. Na engrenagem ⚙️, escolha **App da Web**.
3. Preencha:
   - **Executar como:** Eu (jadentailsbr@gmail.com)
   - **Quem pode acessar:** Qualquer pessoa
4. Clique em **Implantar** e depois em **Autorizar acesso**.
5. O Google vai avisar que o app "não foi verificado". Isso é normal, porque o script é seu. Clique em **Avançado** › **Acessar Rota da Gestão - Suporte (não seguro)** › **Permitir**. A permissão pedida é "enviar e-mails como você".
6. Copie o **URL do app da Web** (termina em `/exec`).
7. Teste colando o URL no navegador. Deve aparecer: `{"ok":true,"servico":"Central de Suporte Rota da Gestão","status":"ativo"}`.

## 3. Ligar no app

No GitHub: **Settings › Secrets and variables › Actions › aba Variables › New repository variable**

- **Name:** `RG_SUPPORT_URL`
- **Value:** o URL copiado no passo 2.6

Depois, em **Actions › Gerar APK › Run workflow**, gere um APK novo. Ou mande o URL para o Claude, que ele faz isso por você. A partir desse APK, o chamado é enviado direto pelo app, e a mensagem "Chamado enviado com sucesso!" só aparece depois que o Gmail confirma o envio.

## Segurança

- O destinatário e o assunto são fixos no script. Ninguém consegue usar o serviço para mandar e-mail a outras pessoas.
- O script aceita no máximo 30 chamados por hora, recusa dados inválidos e não manda e-mail repetido se o app reenviar o mesmo chamado.
- O limite do Gmail para scripts é de 100 e-mails por dia em contas gratuitas.
- Se você alterar o `Code.gs`, faça **Implantar › Gerenciar implantações › editar › Nova versão**. Assim o URL continua o mesmo.
