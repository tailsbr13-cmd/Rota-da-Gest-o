# Passo a passo: gerar o APK no GitHub

O repositório já tem um "robô" (GitHub Actions) que **compila o app sozinho**. Você não precisa instalar Android Studio nem nada no computador.

---

## Parte 1: baixar o APK que já foi gerado

1. Entre em **github.com/tailsbr13-cmd/Rota-da-Gest-o**.
2. Na coluna da direita, clique em **Releases** (ou acesse `.../Rota-da-Gest-o/releases`).
3. Abra a versão mais recente (**Rota da Gestão — build N**).
4. Em **Assets**, toque em **`RotaDaGestao-v1.0.0-buildN.apk`** para baixar.
5. No celular, abra o arquivo. Se aparecer *"instalação bloqueada"*, toque em **Configurações → Permitir desta fonte** e volte.
6. Toque em **Instalar**. Pronto.

> Dica: faça isso direto pelo navegador do celular. Assim o APK já cai no aparelho.

**Atualizações:** cada APK novo instala **por cima** do anterior e **mantém todos os seus dados**, porque todos usam a mesma assinatura.

---

## Parte 2: gerar um APK novo

O APK é gerado **automaticamente** sempre que um código novo chega na branch `main`. Para gerar manualmente:

1. No repositório, clique na aba **Actions** (no topo).
2. À esquerda, clique em **Gerar APK**.
3. À direita, clique em **Run workflow** → confirme a branch **main** → **Run workflow** (botão verde).
4. Aguarde de 5 a 10 minutos. O círculo amarelo vira ✅ verde.
5. O APK aparece em **Releases** (Parte 1). Ele também fica na página da execução, em **Artifacts → RotaDaGestao-APK**, mas vem dentro de um .zip.

### Se aparecer ❌ vermelho

1. Clique na execução que falhou → clique no passo com ❌.
2. Copie as linhas com **`e:`** ou **`error`** (ou tire um print) e me mande aqui na conversa. Eu corrijo.

### Como editar algo e gerar de novo (sem computador)

1. Abra o arquivo no GitHub → ícone de **lápis** (Edit).
2. Faça a mudança → **Commit changes** → **Commit directly to the main branch**.
3. O robô começa sozinho e, em alguns minutos, sai um APK novo em Releases.

---

## Parte 3: preparar para a Google Play Store (quando for publicar)

A Play Store exige um arquivo **.aab** assinado com uma chave **só sua**. O robô já sabe gerar esse arquivo. Falta só cadastrar a chave:

1. **Crie a chave** (uma vez só, num computador com Java):
   ```
   keytool -genkeypair -v -keystore rota-upload.jks -keyalg RSA -keysize 2048 -validity 10000 -alias rota
   ```
   Anote as senhas e **guarde o arquivo `rota-upload.jks` em local seguro**. Se você o perder, não consegue mais atualizar o app na loja.
2. Converta para texto: `base64 -w0 rota-upload.jks > chave.txt` (no Windows: `certutil -encode rota-upload.jks chave.txt` e apague as linhas BEGIN/END).
3. No GitHub: **Settings → Secrets and variables → Actions → New repository secret** e crie:
   - `RG_KEYSTORE_BASE64`: o conteúdo do `chave.txt`
   - `RG_KEYSTORE_PASSWORD`: a senha do arquivo
   - `RG_KEY_ALIAS`: `rota`
   - `RG_KEY_PASSWORD`: a senha da chave
4. Rode o **Gerar APK** de novo (Parte 2). Em **Artifacts** vai aparecer também o **`RotaDaGestao-playstore.aab`**, que é o arquivo enviado no **Google Play Console**.
5. Antes de cada nova versão na loja, aumente `versionCode` (e `versionName`) em `app/build.gradle.kts`.

**Nunca** envie o arquivo `.jks` para o repositório. Ele é público.

---

## Observações

- O APK de **Releases** é de uso direto (instalação manual). É o ideal para você e para outros motoristas testarem.
- Android mínimo: **8.0**.
- Seus dados ficam só no celular. Antes de trocar de aparelho ou reinstalar, use **Ajustes → Backup e restauração → Gerar arquivo de backup**.
