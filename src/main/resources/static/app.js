'use strict';

// Valores monetários e alíquotas trafegam como TEXTO. Este arquivo nunca converte
// valores para Number: só normaliza a entrada e formata a saída.

const UFS = ['AC', 'AL', 'AM', 'AP', 'BA', 'CE', 'DF', 'ES', 'GO', 'MA', 'MG', 'MS', 'MT', 'PA', 'PB', 'PE',
  'PI', 'PR', 'RJ', 'RN', 'RO', 'RR', 'RS', 'SC', 'SE', 'SP', 'TO'];
const ANEXOS = ['I', 'II', 'III', 'IV', 'V'];
const ANEXOS_COM_ISS = ['III', 'IV', 'V'];
const COMPONENTES = ['vProd', 'vFrete', 'vSeg', 'vOutro', 'vDesc', 'vICMS', 'vFCP',
  'vICMSUFDest', 'vFCPUFDest', 'vICMSMono', 'vII'];

const form = document.getElementById('form');
const listaItens = document.getElementById('itens');
const tplItem = document.getElementById('tpl-item');
const resultado = document.getElementById('resultado');
const errosForm = document.getElementById('erros-form');
const estadoAtividades = document.getElementById('estado-atividades');

let atividades = null; // [{codigo, descricao, anexo}] ou null se não carregadas

// ------------------------------------------------------------------ utilitários

function el(tag, attrs, ...filhos) {
  const e = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs || {})) {
    if (v === null || v === undefined || v === false) continue;
    if (k === 'class') e.className = v;
    else e.setAttribute(k, v === true ? '' : v);
  }
  for (const f of filhos.flat()) {
    if (f === null || f === undefined || f === false) continue;
    e.append(f instanceof Node ? f : document.createTextNode(String(f)));
  }
  return e;
}

/** "1.234,56" ou "1234.56" -> "1234.56"; "" -> null; inválido -> undefined. */
function normalizarDecimal(texto) {
  let t = (texto || '').trim().replace(/\s/g, '');
  if (t === '') return null;
  if (t.includes(',')) t = t.replace(/\./g, '').replace(',', '.');
  return /^\d+(\.\d+)?$/.test(t) ? t : undefined;
}

/** Formata decimal em texto ("-1234.5") no padrão pt-BR ("-1.234,5"), sem passar por Number. */
function formatarDecimal(texto, casasMin) {
  if (texto === null || texto === undefined) return null;
  let [inteiro, frac = ''] = String(texto).split('.');
  const negativo = inteiro.startsWith('-');
  if (negativo) inteiro = inteiro.slice(1);
  while (frac.length < casasMin) frac += '0';
  inteiro = inteiro.replace(/\B(?=(\d{3})+(?!\d))/g, '.');
  return (negativo ? '−' : '') + inteiro + (frac ? ',' + frac : '');
}

function moeda(texto) {
  const f = formatarDecimal(texto, 2);
  return f === null ? '—' : (f.startsWith('−') ? '−R$ ' + f.slice(1) : 'R$ ' + f);
}

function percentual(texto) {
  const f = formatarDecimal(texto, 2);
  return f === null ? '—' : f + '%';
}

/** Diferença Simples − Regular. {@code colorir}: verde quando o Simples paga menos, vermelho quando paga mais. */
function diferenca(texto, colorir = true) {
  if (texto === null || texto === undefined) return el('span', { class: 'vazio' }, '—');
  const zero = /^-?0(\.0+)?$/.test(texto);
  const cls = zero || !colorir ? 'dif-zero' : texto.startsWith('-') ? 'dif-menor' : 'dif-maior';
  return el('span', { class: cls }, zero ? moeda('0') : (texto.startsWith('-') ? '' : '+') + moeda(texto));
}

/** Valor {valor, campo} com o campo de origem no tooltip. */
function celulaValor(v, formato = moeda) {
  if (!v) return el('span', { class: 'vazio' }, '—');
  return el('span', { title: v.campo || '', class: v.valor === null ? 'vazio' : null },
    v.valor === null ? '—' : formato(v.valor));
}

// ------------------------------------------------------------------ formulário

function preencherUfs() {
  const sel = form.uf;
  sel.append(el('option', { value: '' }, 'Selecione'));
  UFS.forEach(uf => sel.append(el('option', { value: uf }, uf)));
}

function preencherAnexos() {
  const linha = (anexo, prefixo) => el('tr', {},
    el('th', { scope: 'row' }, anexo),
    el('td', {}, el('input', { name: `${prefixo}${anexo}CBS`, inputmode: 'decimal', 'aria-label': `Anexo ${anexo} pCBSSN` })),
    el('td', {}, el('input', { name: `${prefixo}${anexo}IBS`, inputmode: 'decimal', 'aria-label': `Anexo ${anexo} pIBSSN` })));
  document.getElementById('anexos').append(...ANEXOS.map(a => linha(a, 'anexo')));
  document.getElementById('anexos-sem-iss').append(...ANEXOS_COM_ISS.map(a => linha(a, 'semIss')));
}

/** Anexo que a calculadora deve aplicar ao item, pelo catálogo de atividades e pelo fator r. */
function anexoDoItem(codigo) {
  const a = atividades && atividades.find(x => x.codigo === codigo);
  if (!a) return null;
  const fatorR = form.fatorR.value;
  if (a.sujeitaFatorR && fatorR === '') return { atividade: a, anexo: null };
  if (a.sujeitaFatorR && fatorR === 'true' && a.anexoComFatorR) return { atividade: a, anexo: a.anexoComFatorR };
  return { atividade: a, anexo: a.anexoSemFatorR };
}

function atualizarAnexoItem(no) {
  const r = anexoDoItem(no.querySelector('[data-f=cAtivSN]').value);
  no.querySelector('[data-anexo-item]').textContent = !r ? ''
    : r.anexo ? `Usa o Anexo ${r.anexo}`
      : r.atividade.sujeitaFatorR ? 'Depende do fator r' : 'Sem anexo (não tributável)';
}

function adicionarItem() {
  const no = tplItem.content.firstElementChild.cloneNode(true);
  no.querySelector('.remover').addEventListener('click', () => {
    if (listaItens.children.length > 1) {
      no.remove();
      renumerar();
    }
  });
  const tipo = no.querySelector('[data-f=tipoCodigo]');
  tipo.addEventListener('change', () => {
    no.querySelector('[data-rotulo-codigo]').textContent = tipo.value === 'ncm' ? 'NCM' : 'NBS';
    no.querySelector('[data-f=codigo]').placeholder = tipo.value === 'ncm' ? '8 dígitos' : '9 dígitos';
  });
  no.querySelector('[data-f=codigo]').placeholder = '8 dígitos';
  const ativ = no.querySelector('[data-f=cAtivSN]');
  ativ.addEventListener('change', () => atualizarAnexoItem(no));
  preencherAtividades(ativ);
  listaItens.append(no);
  renumerar();
}

function renumerar() {
  [...listaItens.children].forEach((item, i) => {
    item.querySelector('.num').textContent = i + 1;
    item.querySelector('.remover').hidden = listaItens.children.length === 1;
  });
}

function preencherAtividades(select) {
  const atual = select.value;
  select.replaceChildren();
  if (!atividades) {
    select.append(el('option', { value: '' }, 'Informe a data para carregar'));
    return;
  }
  select.append(el('option', { value: '' }, 'Selecione'));
  atividades.forEach(a => select.append(
    el('option', { value: a.codigo }, `${a.codigo} — ${a.descricao} (Anexo ${a.anexo})`)));
  select.value = atividades.some(a => a.codigo === atual) ? atual : '';
}

async function carregarAtividades() {
  const data = form.data.value;
  if (!data || data < '2027-01-01') {
    atividades = null;
    estadoAtividades.textContent = '';
  } else {
    estadoAtividades.textContent = 'Carregando atividades do Simples…';
    try {
      const r = await fetch(`/api/atividades?data=${encodeURIComponent(data)}&tpDoc=${form.tpDoc.value}`);
      const corpo = await r.json();
      if (!r.ok) throw new Error(corpo.detail || `HTTP ${r.status}`);
      atividades = corpo;
      estadoAtividades.textContent = `${corpo.length} atividades vigentes em ${data.split('-').reverse().join('/')}`;
    } catch (e) {
      atividades = null;
      estadoAtividades.textContent = 'Não foi possível carregar as atividades: ' + e.message;
    }
  }
  listaItens.querySelectorAll('[data-f=cAtivSN]').forEach(preencherAtividades);
  [...listaItens.children].forEach(atualizarAnexoItem);
}

/** Lê o formulário. Devolve {corpo} ou {erros: [texto]}. */
function lerFormulario() {
  const erros = [];
  const dec = (texto, rotulo, obrigatorio) => {
    const v = normalizarDecimal(texto);
    if (v === undefined) erros.push(`${rotulo}: número inválido`);
    else if (v === null && obrigatorio) erros.push(`${rotulo}: obrigatório`);
    return v === undefined ? null : v;
  };
  const txt = v => (v || '').trim() || null;

  const corpo = {
    data: txt(form.data.value),
    tpDoc: form.tpDoc.value,
    crt: form.crt.value,
    uf: txt(form.uf.value),
    municipio: txt(form.municipio.value),
    aliquotasNominais: {
      cbs: dec(form.aliqCbs.value, 'Alíquota nominal CBS', true),
      ibsUf: dec(form.aliqIbsUf.value, 'Alíquota nominal IBS estadual', true),
      ibsMun: dec(form.aliqIbsMun.value, 'Alíquota nominal IBS municipal', true),
    },
    aliquotasSimples: lerAliquotasSimples(dec),
    creditosEntrada: null,
    itens: [],
  };
  const creditoCbs = dec(form.creditoCbs.value, 'Créditos de CBS', false);
  const creditoIbs = dec(form.creditoIbs.value, 'Créditos de IBS', false);
  if (creditoCbs !== null || creditoIbs !== null) corpo.creditosEntrada = { cbs: creditoCbs, ibs: creditoIbs };

  [...listaItens.children].forEach((no, i) => {
    const f = nome => no.querySelector(`[data-f=${nome}]`).value;
    const rot = `Item ${i + 1}`;
    const codigo = txt(f('codigo'));
    const r = anexoDoItem(f('cAtivSN'));
    if (r && r.atividade.sujeitaFatorR && form.fatorR.value === '') {
      erros.push(`${rot}: a atividade ${r.atividade.codigo} depende do fator r; informe-o nas alíquotas do Simples`);
    } else if (r && r.anexo && !corpo.aliquotasSimples['anexo' + r.anexo]) {
      erros.push(`${rot}: a atividade ${r.atividade.codigo} usa o Anexo ${r.anexo}; preencha as alíquotas desse anexo`);
    }
    const componentes = {};
    COMPONENTES.forEach(c => { componentes[c] = dec(f(c), `${rot}, ${c}`, c === 'vProd'); });
    corpo.itens.push({
      ncm: f('tipoCodigo') === 'ncm' ? codigo : null,
      nbs: f('tipoCodigo') === 'nbs' ? codigo : null,
      cClassTrib: txt(f('cClassTrib')),
      cst: txt(f('cst')),
      cAtivSN: txt(f('cAtivSN')),
      componentes,
    });
  });
  return erros.length ? { erros } : { corpo };
}

/** Linha de alíquotas por anexo; anexos em branco ficam de fora (null). */
function lerAliquotasSimples(dec) {
  const par = (prefixo, anexo) => {
    const cbs = form[`${prefixo}${anexo}CBS`].value;
    const ibs = form[`${prefixo}${anexo}IBS`].value;
    if (!cbs.trim() && !ibs.trim()) return null;
    return {
      pCBSSN: dec(cbs, `Anexo ${anexo}, pCBSSN`, true),
      pIBSSN: dec(ibs, `Anexo ${anexo}, pIBSSN`, form.crt.value === '1'),
    };
  };
  const fatorR = form.fatorR.value;
  const linha = { fatorR: fatorR === '' ? null : fatorR === 'true' };
  ANEXOS.forEach(anexo => {
    const p = par('anexo', anexo);
    if (p && ANEXOS_COM_ISS.includes(anexo)) p.semRedistribuicaoISS = par('semIss', anexo);
    linha['anexo' + anexo] = p;
  });
  return linha;
}

/** "itens[0].componentes.vProd" -> "Item 1 › componentes.vProd" */
function rotuloCampo(campo) {
  return campo.replace(/^itens\[(\d+)\]\.?/, (_, i) => `Item ${Number(i) + 1} › `)
    .replace('dataSuportada', 'data').replace('ncmOuNbs', 'NCM/NBS')
    .replace('ibsSimplesInformado', 'alíquotas do Simples')
    .replace(/^aliquotasSimples\.?/, 'Alíquotas do Simples › ');
}

function mostrarErrosForm(titulo, linhas) {
  errosForm.replaceChildren(el('strong', {}, titulo), el('ul', {}, linhas.map(l => el('li', {}, l))));
  errosForm.hidden = false;
  errosForm.scrollIntoView({ behavior: 'smooth', block: 'center' });
}

async function comparar(evento) {
  evento.preventDefault();
  errosForm.hidden = true;
  const lido = lerFormulario();
  if (lido.erros) {
    mostrarErrosForm('Corrija os campos:', lido.erros);
    return;
  }
  const botao = document.getElementById('comparar');
  botao.disabled = true;
  botao.textContent = 'Calculando…';
  try {
    const r = await fetch('/api/comparacoes', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(lido.corpo),
    });
    const corpo = await r.json();
    if (!r.ok) {
      const linhas = (corpo.erros || []).map(e => `${rotuloCampo(e.campo)}: ${e.mensagem}`);
      mostrarErrosForm(corpo.title || `Erro HTTP ${r.status}`, linhas.length ? linhas : [corpo.detail || '']);
      return;
    }
    renderizarResultado(corpo);
  } catch (e) {
    mostrarErrosForm('Não foi possível falar com o comparador', [e.message]);
  } finally {
    botao.disabled = false;
    botao.textContent = 'Comparar';
  }
}

// ------------------------------------------------------------------ resultado

const NOMES_LADO = { regular: 'Regime regular', simples: 'Simples Nacional' };

function blocoSituacao(chave, s) {
  if (s.estado === 'CALCULADO') return null;
  const titulos = {
    INDISPONIVEL: 'calculadora indisponível',
    REJEITADO: `operação rejeitada (HTTP ${s.status})`,
    NAO_ENVIADO: 'não enviado',
  };
  return el('div', { class: 'erro-caixa' },
    el('strong', {}, `${NOMES_LADO[chave]}: ${titulos[s.estado] || s.estado}`),
    s.titulo && el('div', {}, s.titulo),
    s.detalhe && el('div', { class: 'nota' }, s.detalhe),
    listaErros(s.erros));
}

function listaErros(erros) {
  if (!erros || !erros.length) return null;
  return el('ul', { class: 'erros' }, erros.map(e => el('li', {},
    e.codigo && el('code', {}, e.codigo), ' ', e.titulo || '',
    e.detalhe && el('div', { class: 'nota' }, e.detalhe),
    e.ponteiro && el('div', { class: 'nota' }, 'Campo: ', el('code', {}, e.ponteiro)))));
}

const NOME_REGIME = { SIMPLES: 'Simples Nacional', REGULAR: 'regime regular' };

function blocoConclusao(c) {
  if (!c) return null;
  const principal = c.maisBarato === 'EMPATE'
    ? el('p', {}, 'Nesta operação, o CBS + IBS líquido é igual nos dois regimes.')
    : el('p', {}, 'Nesta operação, o ', el('strong', {}, NOME_REGIME[c.maisBarato]), ' sai ',
      el('strong', {}, moeda(c.diferenca)), ' mais barato em CBS + IBS líquido.');
  const creditos = c.creditosInformados
    ? el('p', { class: 'nota' }, 'Já considera os créditos das compras informados, que só abatem no regime regular.')
    : el('p', { class: 'nota' }, 'Sem créditos das compras informados: o regime regular aparece pelo débito bruto. ',
      'Informe os créditos para uma comparação mais realista.');
  const cliente = c.maisCreditoCliente === 'EMPATE'
    ? el('p', {}, 'Para um cliente do regime regular, as duas notas geram o mesmo crédito.')
    : el('p', {}, 'Para um cliente do regime regular, a nota do ', el('strong', {}, NOME_REGIME[c.maisCreditoCliente]),
      ' gera ', el('strong', {}, moeda(c.diferencaCreditoCliente)), ' a mais de crédito de CBS + IBS.');
  const cls = c.maisBarato === 'SIMPLES' ? 'simples' : c.maisBarato === 'REGULAR' ? 'regular' : '';
  return el('div', { class: `conclusao ${cls}` }, principal, creditos, cliente);
}

const SECOES = {
  DEBITO: 'Tributos da operação',
  LIQUIDO: 'Depois dos créditos das compras',
  CLIENTE: 'Para o cliente',
  DETALHE: 'Detalhes',
};

function tabelaResumo(linhas) {
  const corpo = el('tbody', {});
  let secaoAtual = null;
  linhas.forEach(l => {
    if (l.secao !== secaoAtual) {
      secaoAtual = l.secao;
      corpo.append(el('tr', { class: 'secao' }, el('th', { colspan: 4, scope: 'rowgroup' }, SECOES[l.secao] || l.secao)));
    }
    // Só faz sentido colorir (verde = Simples paga menos) nas linhas de imposto.
    const colorir = (l.secao === 'DEBITO' || l.secao === 'LIQUIDO') && l.rotulo !== 'Base de cálculo';
    corpo.append(el('tr', { class: l.principal ? 'principal' : null },
      el('th', { scope: 'row' }, l.rotulo),
      el('td', {}, celulaValor(l.regular)),
      el('td', {}, celulaValor(l.simples)),
      el('td', {}, diferenca(l.diferenca, colorir))));
  });
  return el('table', { class: 'resumo' },
    el('thead', {}, el('tr', {},
      el('th', {}, ''), el('th', { class: 'col-regular' }, 'Regime regular'),
      el('th', { class: 'col-simples' }, 'Simples Nacional'), el('th', {}, 'Diferença (Simples − Regular)'))),
    corpo);
}

function estadoBadge(lado) {
  if (!lado) return el('span', { class: 'badge neutro' }, 'sem resultado');
  const ok = ['CALCULADO', 'CALCULO_SIMULADO'].includes(lado.estado);
  return el('span', { class: `badge ${ok ? 'ok' : 'alerta'}` }, lado.estado);
}

function tabelaItens(itens) {
  const cab = el('thead', {},
    el('tr', {},
      el('th', { rowspan: 2 }, 'Item'),
      el('th', { colspan: 4, class: 'col-regular' }, 'Regime regular'),
      el('th', { colspan: 4, class: 'col-simples' }, 'Simples Nacional'),
      el('th', { rowspan: 2 }, 'Diferença')),
    el('tr', {}, ['Estado', 'Base', 'CBS', 'IBS', 'Estado', 'Base', 'CBS', 'IBS'].map(t => el('th', {}, t))));

  const corpo = el('tbody', {});
  itens.forEach(it => {
    const r = it.regular, s = it.simples;
    corpo.append(el('tr', {},
      el('td', {}, el('strong', {}, it.numero), el('div', { class: 'nota' },
        it.ncm ? `NCM ${it.ncm}` : `NBS ${it.nbs}`, ` · cClassTrib ${it.cClassTrib} · cAtivSN ${it.cAtivSN}`)),
      el('td', {}, estadoBadge(r)),
      el('td', {}, celulaValor(r && r.base ? r.base : it.baseRegular)),
      el('td', {}, cbsIbs(r, 'cbs', 'aliquotaCbs')),
      el('td', {}, cbsIbs(r, 'ibs', 'aliquotaIbs')),
      el('td', {}, estadoBadge(s)),
      el('td', {}, celulaValor(s && s.base ? s.base : it.baseSimples)),
      el('td', {}, cbsIbs(s, 'cbs', 'aliquotaCbs')),
      el('td', {}, cbsIbs(s, 'ibs', 'aliquotaIbs')),
      el('td', {}, diferenca(it.diferenca))));
    corpo.append(el('tr', { class: 'detalhe' }, el('td', { colspan: 10 }, detalheItem(it))));
  });
  return el('table', { class: 'itens' }, cab, corpo);
}

function cbsIbs(lado, chaveValor, chaveAliquota) {
  if (!lado) return el('span', { class: 'vazio' }, '—');
  return el('span', {}, celulaValor(lado[chaveValor]),
    lado[chaveAliquota] && lado[chaveAliquota].valor !== null
      ? el('div', { class: 'nota' }, celulaValor(lado[chaveAliquota], percentual)) : null);
}

function detalheItem(it) {
  const colunas = [['regular', it.regular], ['simples', it.simples]].map(([chave, lado]) => {
    if (!lado) return el('div', { class: `col-${chave}` }, el('h4', {}, NOMES_LADO[chave]),
      el('p', { class: 'nota' }, 'Sem resultado deste lado (veja a situação acima).'));
    const detalhes = Object.entries(lado.detalhes || {});
    const memoria = Object.entries(lado.memoria || {});
    return el('div', { class: `col-${chave}` },
      el('h4', {}, NOMES_LADO[chave]),
      lado.motivo && el('p', { class: 'aviso' }, lado.motivo),
      detalhes.length ? el('dl', {}, detalhes.flatMap(([rot, v]) => [
        el('dt', {}, rot),
        el('dd', {}, celulaValor(v, rot.startsWith('Alíquota') ? percentual : /^\d|^-/.test(v.valor) ? moeda : x => x)),
      ])) : null,
      memoria.length ? el('div', { class: 'memoria' }, memoria.map(([trib, txt]) =>
        el('p', {}, el('strong', {}, trib + ': '), txt))) : null,
      listaErros(lado.erros));
  });
  return el('details', {}, el('summary', {}, 'Memória de cálculo, detalhes e erros'),
    el('div', { class: 'duas-colunas' }, colunas));
}

function renderizarResultado(r) {
  resultado.replaceChildren(
    el('h2', {}, 'Resultado'),
    blocoSituacao('regular', r.regular),
    blocoSituacao('simples', r.simples),
    blocoConclusao(r.conclusao),
    tabelaResumo(r.resumo),
    r.avisos && r.avisos.length
      ? el('div', { class: 'avisos' }, el('strong', {}, 'Avisos'), el('ul', {}, r.avisos.map(a => el('li', {}, a))))
      : null,
    el('h3', {}, 'Por item'),
    el('div', { class: 'rolagem' }, tabelaItens(r.itens)),
    el('p', { class: 'rodape' },
      'Premissas: créditos das compras só abatem no regime regular; um cliente do regime regular se credita da ',
      'CBS/IBS destacada na nota do regime regular e do valor devido pelo Simples na nota do Simples. ',
      'A comparação cobre só CBS e IBS desta operação, não a apuração do período nem os demais tributos do Simples. ',
      'Simulação educacional, não orientação tributária. ',
      'Passe o mouse sobre um valor para ver o campo de origem na resposta da calculadora. ',
      `Operação ${r.id}.`));
  resultado.hidden = false;
  resultado.scrollIntoView({ behavior: 'smooth' });
}

// ------------------------------------------------------------------ inicialização

preencherUfs();
preencherAnexos();
adicionarItem();
form.addEventListener('submit', comparar);
form.data.addEventListener('change', carregarAtividades);
form.tpDoc.addEventListener('change', carregarAtividades);
document.getElementById('adicionar-item').addEventListener('click', adicionarItem);
form.fatorR.addEventListener('change', () => [...listaItens.children].forEach(atualizarAnexoItem));
