/**
 * ROTA DA GESTÃO — Serviço de envio da Central de Suporte
 * Google Apps Script publicado como "App da Web" na conta Google do dono do app.
 *
 * - Recebe o chamado do aplicativo (JSON) e envia um e-mail para DESTINATARIO, com a imagem anexada.
 * - Destinatário e assunto são FIXOS aqui: o app não escolhe para quem envia (não vira "spam relay").
 * - Não há senha nem token no aplicativo: o envio usa a permissão da própria conta Google (MailApp).
 * - Só responde ok:true DEPOIS que o Gmail aceitou o envio. O app só mostra "sucesso" com essa confirmação.
 */

var DESTINATARIO = 'jadentailsbr@gmail.com';
var LIMITE_POR_HORA = 30;            // proteção contra abuso
var MAX_DESCRICAO = 8000;
var MAX_IMAGEM_BYTES = 8 * 1024 * 1024;
var CATEGORIAS = { SUGGESTION: 'Sugestão de melhoria', PROBLEM: 'Relatar problema' };
var TIPOS_IMAGEM = { 'image/jpeg': 'jpg', 'image/jpg': 'jpg', 'image/png': 'png' };

function resposta_(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}

function texto_(v, max) {
  if (typeof v !== 'string') return '';
  v = v.trim();
  return v.length > max ? v.substring(0, max) : v;
}

function doGet() {
  return resposta_({ ok: true, servico: 'Central de Suporte Rota da Gestão', status: 'ativo' });
}

function doPost(e) {
  var dados;
  try {
    dados = JSON.parse(e && e.postData && e.postData.contents ? e.postData.contents : '');
  } catch (err) {
    return resposta_({ ok: false, error: 'chamado inválido' });
  }

  var id = texto_(dados.ticketId, 40);
  var categoria = CATEGORIAS[dados.category];
  var descricao = texto_(dados.description, MAX_DESCRICAO);
  if (!/^RG-\d{8}-\d{4}-[A-Z2-9]{4}$/.test(id) || !categoria || descricao.length < 1) {
    return resposta_({ ok: false, error: 'chamado inválido' });
  }

  // Limite de envios por hora (contador simples no cache do script)
  var cache = CacheService.getScriptCache();
  var chave = 'envios-' + Utilities.formatDate(new Date(), 'GMT', 'yyyyMMddHH');
  var total = Number(cache.get(chave) || 0);
  if (total >= LIMITE_POR_HORA) {
    return resposta_({ ok: false, error: 'limite de envios atingido, tente mais tarde' });
  }

  // Evita e-mail duplicado se o app reenviar o mesmo chamado (ex.: conexão caiu depois do envio)
  if (cache.get('chamado-' + id)) {
    return resposta_({ ok: true, ticketId: id, duplicado: true });
  }

  var anexos = [];
  if (dados.image && dados.image.base64) {
    var ext = TIPOS_IMAGEM[String(dados.image.mime || '').toLowerCase()];
    if (!ext) return resposta_({ ok: false, error: 'formato de imagem inválido' });
    var bytes;
    try {
      bytes = Utilities.base64Decode(dados.image.base64);
    } catch (err) {
      return resposta_({ ok: false, error: 'imagem inválida' });
    }
    if (bytes.length > MAX_IMAGEM_BYTES) return resposta_({ ok: false, error: 'imagem muito grande' });
    anexos.push(Utilities.newBlob(bytes, dados.image.mime, id + '.' + ext));
  }

  var corpo = [
    'Aplicativo: Rota da Gestão',
    'Versão instalada: ' + texto_(dados.appVersion, 30) + ' (build ' + Number(dados.versionCode || 0) + ')',
    'Categoria: ' + categoria,
    'Data e horário do envio: ' + texto_(dados.createdAt, 40),
    'Identificador do chamado: ' + id,
    'Aparelho: ' + texto_(dados.device, 120),
    'Imagem anexada: ' + (anexos.length ? 'sim' : 'não'),
    '',
    'Descrição:',
    descricao
  ].join('\n');

  try {
    MailApp.sendEmail({
      to: DESTINATARIO,
      subject: '[ROTA DA GESTÃO] - ' + categoria,
      body: corpo,
      attachments: anexos,
      name: 'Central de Suporte · Rota da Gestão'
    });
  } catch (err) {
    return resposta_({ ok: false, error: 'falha no envio do e-mail: ' + err.message });
  }

  cache.put(chave, String(total + 1), 3600);
  cache.put('chamado-' + id, '1', 21600);
  return resposta_({ ok: true, ticketId: id });
}
