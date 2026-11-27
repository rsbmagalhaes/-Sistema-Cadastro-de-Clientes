package br.sistema.crud.jdbc.web;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.nio.charset.Charset;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import br.sistema.crud.jdbc.bo.LoginBO;
import br.sistema.crud.jdbc.bo.PessoaBO;
import br.sistema.crud.jdbc.bo.UfBO;
import br.sistema.crud.jdbc.dto.EnderecoDTO;
import br.sistema.crud.jdbc.dto.LoginDTO;
import br.sistema.crud.jdbc.dto.PessoaDTO;
import br.sistema.crud.jdbc.dto.UfDTO;
import br.sistema.crud.jdbc.exception.NegocioException;
import br.sistema.crud.jdbc.exception.ValidacaoException;

/**
 * Roteador HTTP da aplicação. Rotas:
 * <pre>
 * GET  /login                     POST /login          POST /logout
 * GET  /pessoas                   (listagem)
 * GET  /pessoas/nova              POST /pessoas/nova
 * GET  /pessoas/{id}/editar       POST /pessoas/{id}/editar
 * GET  /pessoas/{id}/excluir      POST /pessoas/{id}/excluir      (GET = confirmação)
 * GET  /pessoas/excluir-todas     POST /pessoas/excluir-todas
 * GET  /consulta
 * </pre>
 * Todo POST exige o token CSRF da sessão; todas as rotas, exceto /login, exigem sessão autenticada.
 */
final class AppHandler implements HttpHandler {

	private static final Logger LOG = Logger.getLogger(AppHandler.class.getName());
	private static final Charset UTF8 = Charset.forName("UTF-8");
	private static final int MAX_BODY = 64 * 1024;
	private static final int MAX_FALHAS = 5;
	private static final long JANELA_MS = 5L * 60 * 1000;
	private static final String[] CAB_LISTAGEM = { "Id", "Nome", "CPF", "Sexo", "Dt. Nasc.", "Logradouro", "CEP", "UF" };
	private static final String[] CAB_CONSULTA = { "Id", "Nome", "CPF", "Endereço", "Sexo", "Dt. Nasc." };

	private final Sessoes sessoes = new Sessoes();
	private final Map<String, long[]> falhas = new LinkedHashMap<String, long[]>();

	private static final class HttpErro extends RuntimeException {
		private static final long serialVersionUID = 1L;
		final int status;

		HttpErro(int status, String msg) {
			super(msg);
			this.status = status;
		}
	}

	@Override
	public void handle(HttpExchange ex) throws IOException {
		try {
			Sessoes.Sessao s = sessoes.obter(ex);
			try {
				rotear(ex, s);
			} catch (HttpErro e) {
				enviar(ex, e.status, Html.pagina("Erro", s, e.getMessage(), "<p><a href=\"/\">Voltar ao início</a></p>"));
			}
		} catch (Throwable t) {
			LOG.log(Level.SEVERE, "Erro nao tratado", t);
			try {
				enviar(ex, 500, "<!DOCTYPE html><meta charset=\"utf-8\"><title>Erro</title><p>Erro interno do servidor.</p>");
			} catch (IOException ignorada) {
				// resposta já iniciada
			}
		} finally {
			ex.close();
		}
	}

	// ------------------------------------------------------------------ roteamento

	private void rotear(HttpExchange ex, Sessoes.Sessao s) throws IOException {
		String metodo = ex.getRequestMethod();
		String path = ex.getRequestURI().getPath();

		if ("/estilo.css".equals(path) && "GET".equals(metodo)) {
			enviarBytes(ex, 200, "text/css; charset=utf-8", Html.CSS.getBytes(UTF8), "public, max-age=3600");
			return;
		}
		boolean post = "POST".equals(metodo);
		if (!post && !"GET".equals(metodo)) {
			throw new HttpErro(405, "Método não permitido.");
		}
		Map<String, String> form = post ? lerForm(ex) : parse(ex.getRequestURI().getRawQuery());
		if (post && !s.csrfValido(form.get("_csrf"))) {
			throw new HttpErro(403, "Requisição inválida (token CSRF). Recarregue a página e tente novamente.");
		}

		String[] seg = segmentos(path);

		if (seg.length == 1 && "login".equals(seg[0])) {
			if (post) {
				postLogin(ex, s, form);
			} else if (s.logado()) {
				redirecionar(ex, "/pessoas");
			} else {
				enviar(ex, 200, Html.login(s, null));
			}
			return;
		}
		if (!s.logado()) {
			redirecionar(ex, "/login");
			return;
		}
		if (seg.length == 0) {
			redirecionar(ex, "/pessoas");
		} else if (seg.length == 1 && "logout".equals(seg[0])) {
			if (!post) {
				throw new HttpErro(405, "Método não permitido.");
			}
			sessoes.encerrar(ex, s);
			redirecionar(ex, "/login");
		} else if (seg.length == 1 && "consulta".equals(seg[0]) && !post) {
			consulta(ex, s, form);
		} else if ("pessoas".equals(seg[0])) {
			rotearPessoas(ex, s, seg, form, post);
		} else {
			throw new HttpErro(404, "Página não encontrada.");
		}
	}

	private void rotearPessoas(HttpExchange ex, Sessoes.Sessao s, String[] seg, Map<String, String> form, boolean post)
			throws IOException {
		if (seg.length == 1 && !post) {
			listagem(ex, s);
		} else if (seg.length == 2 && "nova".equals(seg[1])) {
			if (post) {
				postNova(ex, s, form);
			} else {
				formulario(ex, s, 200, "Nova pessoa", "/pessoas/nova", "Cadastrar", valoresVazios(), listaUfs());
			}
		} else if (seg.length == 2 && "excluir-todas".equals(seg[1])) {
			if (post) {
				excluirTodas(ex, s);
			} else {
				enviar(ex, 200, Html.confirmacao(s, "Deseja realmente remover TODAS as pessoas cadastradas?",
						"/pessoas/excluir-todas", "/pessoas"));
			}
		} else if (seg.length == 3 && "editar".equals(seg[2])) {
			int id = parseId(seg[1]);
			if (post) {
				postEditar(ex, s, id, form);
			} else {
				getEditar(ex, s, id);
			}
		} else if (seg.length == 3 && "excluir".equals(seg[2])) {
			int id = parseId(seg[1]);
			if (post) {
				excluir(ex, s, id);
			} else {
				PessoaDTO p = buscar(id);
				enviar(ex, 200, Html.confirmacao(s, "Deseja realmente remover " + p.getNome() + "?",
						"/pessoas/" + id + "/excluir", "/pessoas"));
			}
		} else {
			throw new HttpErro(404, "Página não encontrada.");
		}
	}

	// ------------------------------------------------------------------ login

	private void postLogin(HttpExchange ex, Sessoes.Sessao s, Map<String, String> form) throws IOException {
		String ip = ex.getRemoteAddress().getAddress().getHostAddress();
		if (bloqueado(ip)) {
			enviar(ex, 429, Html.login(s, "Muitas tentativas de login. Aguarde alguns minutos."));
			return;
		}
		LoginDTO dto = new LoginDTO();
		dto.setNome(aparar(form.get("login")));
		dto.setSenha(form.get("senha") == null ? "" : form.get("senha"));
		try {
			if (new LoginBO().logar(dto)) {
				limparFalhas(ip);
				sessoes.renovar(ex, s, dto.getNome());
				redirecionar(ex, "/pessoas");
			} else {
				registrarFalha(ip);
				enviar(ex, 401, Html.login(s, "Login ou senha inválidos."));
			}
		} catch (NegocioException e) {
			enviar(ex, e.getCause() == null ? 400 : 500, Html.login(s, mensagem(e)));
		}
	}

	private synchronized boolean bloqueado(String ip) {
		long[] f = falhas.get(ip);
		if (f == null) {
			return false;
		}
		if (System.currentTimeMillis() - f[1] > JANELA_MS) {
			falhas.remove(ip);
			return false;
		}
		return f[0] >= MAX_FALHAS;
	}

	private synchronized void registrarFalha(String ip) {
		long agora = System.currentTimeMillis();
		if (falhas.size() > 1000) {
			java.util.Iterator<long[]> it = falhas.values().iterator();
			while (it.hasNext()) {
				if (agora - it.next()[1] > JANELA_MS) {
					it.remove();
				}
			}
		}
		long[] f = falhas.get(ip);
		if (f == null || agora - f[1] > JANELA_MS) {
			falhas.put(ip, new long[] { 1, agora });
		} else {
			f[0]++;
		}
	}

	private synchronized void limparFalhas(String ip) {
		falhas.remove(ip);
	}

	// ------------------------------------------------------------------ pessoas

	private void listagem(HttpExchange ex, Sessoes.Sessao s) throws IOException {
		StringBuilder h = new StringBuilder();
		try {
			String[][] linhas = new PessoaBO().listagem(new ArrayList<Integer>());
			h.append("<div class=\"barra\"><h1>Listagem</h1><div class=\"linha\">")
					.append("<a class=\"btn\" href=\"/pessoas/nova\">Nova pessoa</a>");
			if (linhas.length > 0) {
				h.append("<a class=\"btn perigo\" href=\"/pessoas/excluir-todas\">Deletar tudo</a>");
			}
			h.append("</div></div>");
			Html.tabela(h, CAB_LISTAGEM, linhas);
			enviar(ex, 200, Html.pagina("Listagem", s, null, h.toString()));
		} catch (NegocioException e) {
			enviar(ex, 500, Html.pagina("Listagem", s, mensagem(e), ""));
		}
	}

	private void consulta(HttpExchange ex, Sessoes.Sessao s, Map<String, String> p) throws IOException {
		String erro = null;
		String[][] linhas = new String[0][];
		String cpfTxt = aparar(p.get("cpf"));
		Long cpf = null;
		if (!cpfTxt.isEmpty()) {
			if (cpfTxt.matches("\\d{1,11}")) {
				cpf = Long.valueOf(cpfTxt);
			} else {
				erro = "CPF do filtro deve ser numérico (até 11 dígitos).";
			}
		}
		Character sexo = "M".equals(p.get("sexo")) ? Character.valueOf('M')
				: "F".equals(p.get("sexo")) ? Character.valueOf('F') : null;
		String ordem = "cpf".equals(p.get("ordem")) ? "cpf" : "nome";
		if (erro == null) {
			try {
				linhas = new PessoaBO().listaConsulta(limitar(aparar(p.get("nome")), 100), cpf, sexo, ordem);
			} catch (NegocioException e) {
				erro = mensagem(e);
			}
		}
		StringBuilder h = new StringBuilder("<div class=\"barra\"><h1>Consulta</h1></div>");
		h.append(Html.filtroConsulta(p));
		Html.tabela(h, CAB_CONSULTA, linhas);
		enviar(ex, erro == null ? 200 : 400, Html.pagina("Consulta", s, erro, h.toString()));
	}

	private void postNova(HttpExchange ex, Sessoes.Sessao s, Map<String, String> f) throws IOException {
		List<UfDTO> ufs = Collections.emptyList();
		try {
			ufs = new UfBO().listaUfs();
			new PessoaBO().cadastrar(montar(f, ufs));
			s.flash("Cadastro efetuado com sucesso!", false);
			redirecionar(ex, "/pessoas");
		} catch (ValidacaoException e) {
			formulario(ex, s, 422, "Nova pessoa", "/pessoas/nova", "Cadastrar", f, ufs, e.getMessage());
		} catch (NegocioException e) {
			formulario(ex, s, 500, "Nova pessoa", "/pessoas/nova", "Cadastrar", f, ufs, mensagem(e));
		}
	}

	private void getEditar(HttpExchange ex, Sessoes.Sessao s, int id) throws IOException {
		PessoaDTO p = buscar(id);
		formulario(ex, s, 200, "Editar pessoa", "/pessoas/" + id + "/editar", "Salvar", valores(p), listaUfs());
	}

	private void postEditar(HttpExchange ex, Sessoes.Sessao s, int id, Map<String, String> f) throws IOException {
		String acao = "/pessoas/" + id + "/editar";
		List<UfDTO> ufs = Collections.emptyList();
		try {
			PessoaDTO atual = buscar(id);
			ufs = new UfBO().listaUfs();
			if (atual.getEnderecoDTO() == null) {
				throw new ValidacaoException("Pessoa sem endereço cadastrado; não é possível editar.");
			}
			PessoaDTO novo = montar(f, ufs);
			novo.setIdPessoa(id);
			// o id do endereço vem do banco, nunca do formulário
			novo.getEnderecoDTO().setIdEndereco(atual.getEnderecoDTO().getIdEndereco());
			new PessoaBO().atualizar(novo);
			s.flash("Pessoa atualizada com sucesso!", false);
			redirecionar(ex, "/pessoas");
		} catch (ValidacaoException e) {
			formulario(ex, s, 422, "Editar pessoa", acao, "Salvar", f, ufs, e.getMessage());
		} catch (NegocioException e) {
			formulario(ex, s, 500, "Editar pessoa", acao, "Salvar", f, ufs, mensagem(e));
		}
	}

	private void excluir(HttpExchange ex, Sessoes.Sessao s, int id) throws IOException {
		try {
			new PessoaBO().removePessoa(id);
			s.flash("Pessoa removida com sucesso!", false);
		} catch (NegocioException e) {
			s.flash(mensagem(e), true);
		}
		redirecionar(ex, "/pessoas");
	}

	private void excluirTodas(HttpExchange ex, Sessoes.Sessao s) throws IOException {
		try {
			new PessoaBO().removeTudo();
			s.flash("Pessoas removidas com sucesso!", false);
		} catch (NegocioException e) {
			s.flash(mensagem(e), true);
		}
		redirecionar(ex, "/pessoas");
	}

	private PessoaDTO buscar(int id) {
		try {
			PessoaDTO p = new PessoaBO().buscaPorId(id);
			if (p == null) {
				throw new HttpErro(404, "Pessoa não encontrada.");
			}
			return p;
		} catch (NegocioException e) {
			throw new HttpErro(500, mensagem(e));
		}
	}

	private List<UfDTO> listaUfs() {
		try {
			return new UfBO().listaUfs();
		} catch (NegocioException e) {
			throw new HttpErro(500, mensagem(e));
		}
	}

	/** Valida os campos do formulário (reaproveitando as regras do PessoaBO) e monta o DTO. */
	private PessoaDTO montar(Map<String, String> f, List<UfDTO> ufs) throws ValidacaoException {
		PessoaBO bo = new PessoaBO();
		String nome = aparar(f.get("nome"));
		String cpf = aparar(f.get("cpf"));
		String nasc = aparar(f.get("nasc"));
		bo.validaNome(nome);
		bo.validaCpf(cpf);
		bo.validaDtNasc(nasc);
		String sexo = f.get("sexo");
		if (!"M".equals(sexo) && !"F".equals(sexo)) {
			throw new ValidacaoException("Sexo inválido!");
		}

		EnderecoDTO e = new EnderecoDTO();
		e.setLogradouro(aparar(f.get("logradouro")));
		e.setBairro(aparar(f.get("bairro")));
		e.setCidade(aparar(f.get("cidade")));
		String numero = aparar(f.get("numero"));
		String cep = aparar(f.get("cep"));
		if (!numero.isEmpty() && !numero.matches("\\d{1,18}")) {
			throw new ValidacaoException("Número deve ser numérico!");
		}
		if (!cep.isEmpty() && !cep.matches("\\d{1,9}")) {
			throw new ValidacaoException("CEP deve ter somente números!");
		}
		e.setNumero(numero.isEmpty() ? null : Long.valueOf(numero));
		e.setCep(cep.isEmpty() ? null : Integer.valueOf(cep));
		e.setUfDTO(ufPorId(f.get("uf"), ufs));
		bo.validaEndereco(e);

		PessoaDTO p = new PessoaDTO();
		p.setNome(nome);
		p.setCpf(Long.valueOf(cpf));
		p.setSexo(sexo.charAt(0));
		p.setEnderecoDTO(e);
		try {
			SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy");
			sdf.setLenient(false);
			p.setDtNascimento(sdf.parse(nasc));
		} catch (ParseException ex) {
			throw new ValidacaoException("Formato inválido de data!");
		}
		return p;
	}

	private UfDTO ufPorId(String id, List<UfDTO> ufs) throws ValidacaoException {
		if (id != null && id.matches("\\d{1,9}")) {
			int n = Integer.parseInt(id);
			for (UfDTO uf : ufs) {
				if (uf.getIdUF() != null && uf.getIdUF() == n) {
					return uf;
				}
			}
		}
		throw new ValidacaoException("UF inválida!");
	}

	private Map<String, String> valoresVazios() {
		Map<String, String> v = new LinkedHashMap<String, String>();
		v.put("sexo", "M");
		return v;
	}

	private Map<String, String> valores(PessoaDTO p) {
		Map<String, String> v = new LinkedHashMap<String, String>();
		v.put("nome", p.getNome());
		v.put("cpf", String.format("%011d", p.getCpf()));
		v.put("nasc", new SimpleDateFormat("dd/MM/yyyy").format(p.getDtNascimento()));
		v.put("sexo", String.valueOf(p.getSexo()));
		EnderecoDTO e = p.getEnderecoDTO();
		if (e != null) {
			v.put("logradouro", e.getLogadouro());
			v.put("bairro", e.getBairro());
			v.put("cidade", e.getCidade());
			v.put("numero", e.getNumero() == null ? "" : e.getNumero().toString());
			v.put("cep", e.getCep() == null ? "" : e.getCep().toString());
			v.put("uf", e.getUfDTO() == null ? "" : String.valueOf(e.getUfDTO().getIdUF()));
		}
		return v;
	}

	private void formulario(HttpExchange ex, Sessoes.Sessao s, int status, String titulo, String acao, String botao,
			Map<String, String> v, List<UfDTO> ufs) throws IOException {
		formulario(ex, s, status, titulo, acao, botao, v, ufs, null);
	}

	private void formulario(HttpExchange ex, Sessoes.Sessao s, int status, String titulo, String acao, String botao,
			Map<String, String> v, List<UfDTO> ufs, String erro) throws IOException {
		enviar(ex, status, Html.pagina(titulo, s, erro, Html.formPessoa(s, titulo, acao, botao, v, ufs)));
	}

	// ------------------------------------------------------------------ utilitários HTTP

	/** Erros de banco (com causa) não são mostrados ao usuário; ficam só no log do servidor. */
	private String mensagem(Exception e) {
		if (e.getCause() != null) {
			LOG.log(Level.WARNING, "Falha na operacao", e);
			return "Não foi possível concluir a operação. Tente novamente mais tarde.";
		}
		return e.getMessage();
	}

	private int parseId(String s) {
		if (!s.matches("\\d{1,9}")) {
			throw new HttpErro(404, "Página não encontrada.");
		}
		return Integer.parseInt(s);
	}

	private String[] segmentos(String path) {
		List<String> r = new ArrayList<String>();
		for (String p : path.split("/")) {
			if (!p.isEmpty()) {
				r.add(p);
			}
		}
		return r.toArray(new String[r.size()]);
	}

	private Map<String, String> lerForm(HttpExchange ex) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		InputStream in = ex.getRequestBody();
		byte[] buf = new byte[4096];
		int n;
		while ((n = in.read(buf)) != -1) {
			out.write(buf, 0, n);
			if (out.size() > MAX_BODY) {
				throw new HttpErro(413, "Requisição muito grande.");
			}
		}
		return parse(new String(out.toByteArray(), UTF8));
	}

	private Map<String, String> parse(String q) {
		Map<String, String> m = new LinkedHashMap<String, String>();
		if (q == null || q.isEmpty()) {
			return m;
		}
		for (String par : q.split("&")) {
			if (par.isEmpty()) {
				continue;
			}
			int i = par.indexOf('=');
			String k = i < 0 ? par : par.substring(0, i);
			String v = i < 0 ? "" : par.substring(i + 1);
			m.put(decodificar(k), decodificar(v));
		}
		return m;
	}

	private String decodificar(String s) {
		try {
			return URLDecoder.decode(s, "UTF-8");
		} catch (UnsupportedEncodingException e) {
			throw new IllegalStateException(e);
		} catch (IllegalArgumentException e) {
			throw new HttpErro(400, "Requisição malformada.");
		}
	}

	private static String aparar(String s) {
		return s == null ? "" : s.trim();
	}

	private static String limitar(String s, int max) {
		return s.length() > max ? s.substring(0, max) : s;
	}

	private void redirecionar(HttpExchange ex, String destino) throws IOException {
		ex.getResponseHeaders().set("Location", destino);
		cabecalhosSeguranca(ex);
		ex.sendResponseHeaders(303, -1);
	}

	private void enviar(HttpExchange ex, int status, String html) throws IOException {
		enviarBytes(ex, status, "text/html; charset=utf-8", html.getBytes(UTF8), "no-store");
	}

	private void enviarBytes(HttpExchange ex, int status, String tipo, byte[] corpo, String cache) throws IOException {
		ex.getResponseHeaders().set("Content-Type", tipo);
		ex.getResponseHeaders().set("Cache-Control", cache);
		cabecalhosSeguranca(ex);
		ex.sendResponseHeaders(status, corpo.length);
		OutputStream os = ex.getResponseBody();
		os.write(corpo);
		os.close();
	}

	private void cabecalhosSeguranca(HttpExchange ex) {
		ex.getResponseHeaders().set("Content-Security-Policy",
				"default-src 'none'; style-src 'self'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'");
		ex.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
		ex.getResponseHeaders().set("X-Frame-Options", "DENY");
		ex.getResponseHeaders().set("Referrer-Policy", "no-referrer");
	}
}
