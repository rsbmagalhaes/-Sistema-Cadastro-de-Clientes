package br.sistema.crud.jdbc.web;

import java.util.List;
import java.util.Map;

import br.sistema.crud.jdbc.dto.UfDTO;

/** Geração do HTML. Todo texto dinâmico passa por {@link #esc(Object)}. */
final class Html {

	static final String CSS =
			"*{box-sizing:border-box}"
			+ "body{margin:0;font-family:system-ui,-apple-system,Segoe UI,sans-serif;background:#f4f5f7;color:#222}"
			+ "header{display:flex;align-items:center;gap:1.5rem;background:#1f3a5f;color:#fff;padding:.6rem 1rem}"
			+ "header nav{display:flex;gap:1rem;flex:1}header a{color:#fff;text-decoration:none}header a:hover{text-decoration:underline}"
			+ ".sair{display:flex;align-items:center;gap:.6rem;margin:0}"
			+ "main{max-width:1000px;margin:1.5rem auto;padding:0 1rem}"
			+ "h1{font-size:1.4rem;margin:0}.barra{display:flex;justify-content:space-between;align-items:center;margin-bottom:1rem}"
			+ ".aviso{padding:.7rem 1rem;border-radius:4px;margin-bottom:1rem}"
			+ ".ok{background:#e3f4e6;border:1px solid #9ad2a4}.erro{background:#fdeaea;border:1px solid #e3a0a0}"
			+ "fieldset{background:#fff;border:1px solid #d5d8de;border-radius:6px;margin:0 0 1rem;padding:1rem;"
			+ "display:grid;grid-template-columns:repeat(auto-fit,minmax(220px,1fr));gap:.8rem}"
			+ "legend{font-weight:600;padding:0 .4rem}label{display:flex;flex-direction:column;font-size:.9rem;gap:.25rem}"
			+ "input,select{padding:.45rem;border:1px solid #b9bfc9;border-radius:4px;font:inherit}"
			+ "button,.btn{display:inline-block;padding:.5rem 1rem;border:0;border-radius:4px;background:#2b6cb0;color:#fff;"
			+ "font:inherit;cursor:pointer;text-decoration:none}"
			+ ".perigo{background:#c53030;color:#fff}a.perigo{background:none;color:#c53030}"
			+ ".sec{background:#6b7280}.rolagem{overflow-x:auto}"
			+ "table{width:100%;border-collapse:collapse;background:#fff}"
			+ "th,td{padding:.5rem .7rem;border-bottom:1px solid #e5e7eb;text-align:left;font-size:.9rem}"
			+ "th{background:#eef1f5}.acoes{white-space:nowrap}.vazio{color:#666}"
			+ ".login{max-width:340px;margin:12vh auto}.login fieldset{grid-template-columns:1fr}"
			+ ".linha{display:flex;gap:.6rem;align-items:center;flex-wrap:wrap}";

	private Html() {
	}

	static String esc(Object o) {
		if (o == null) {
			return "";
		}
		String s = o.toString();
		StringBuilder b = new StringBuilder(s.length() + 16);
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			switch (c) {
			case '&': b.append("&amp;"); break;
			case '<': b.append("&lt;"); break;
			case '>': b.append("&gt;"); break;
			case '"': b.append("&quot;"); break;
			case '\'': b.append("&#39;"); break;
			default: b.append(c);
			}
		}
		return b.toString();
	}

	static String csrf(Sessoes.Sessao s) {
		return "<input type=\"hidden\" name=\"_csrf\" value=\"" + esc(s.csrf()) + "\">";
	}

	static String pagina(String titulo, Sessoes.Sessao s, String erro, String corpo) {
		StringBuilder h = new StringBuilder(2048);
		h.append("<!DOCTYPE html><html lang=\"pt-BR\"><head><meta charset=\"utf-8\">")
				.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
				.append("<title>").append(esc(titulo)).append(" - Cadastro de Clientes</title>")
				.append("<link rel=\"stylesheet\" href=\"/estilo.css\"></head><body>");
		if (s.logado()) {
			h.append("<header><strong>Cadastro de Clientes</strong><nav>")
					.append("<a href=\"/pessoas\">Listagem</a><a href=\"/pessoas/nova\">Cadastro</a>")
					.append("<a href=\"/consulta\">Consulta</a></nav>")
					.append("<form method=\"post\" action=\"/logout\" class=\"sair\"><span>").append(esc(s.usuario()))
					.append("</span>").append(csrf(s)).append("<button type=\"submit\" class=\"sec\">Sair</button></form></header>");
		}
		h.append("<main>");
		String[] flash = s.consumirFlash();
		if (flash != null) {
			h.append("<div class=\"aviso ").append(flash[1]).append("\">").append(esc(flash[0])).append("</div>");
		}
		if (erro != null) {
			h.append("<div class=\"aviso erro\">").append(esc(erro)).append("</div>");
		}
		h.append(corpo).append("</main></body></html>");
		return h.toString();
	}

	static String login(Sessoes.Sessao s, String erro) {
		String corpo = "<div class=\"login\"><h1>Acesso ao sistema</h1><br>"
				+ "<form method=\"post\" action=\"/login\">" + csrf(s)
				+ "<fieldset><label>Login<input name=\"login\" autocomplete=\"username\" autofocus></label>"
				+ "<label>Senha<input type=\"password\" name=\"senha\" autocomplete=\"current-password\"></label>"
				+ "<button type=\"submit\">Logar</button></fieldset></form></div>";
		return pagina("Login", s, erro, corpo);
	}

	static String confirmacao(Sessoes.Sessao s, String mensagem, String acao, String voltar) {
		String corpo = "<h1>Confirmação</h1><p>" + esc(mensagem) + "</p>"
				+ "<form method=\"post\" action=\"" + esc(acao) + "\" class=\"linha\">" + csrf(s)
				+ "<button type=\"submit\" class=\"perigo\">Confirmar</button>"
				+ "<a class=\"btn sec\" href=\"" + esc(voltar) + "\">Cancelar</a></form>";
		return pagina("Confirmação", s, null, corpo);
	}

	static void tabela(StringBuilder h, String[] cabecalho, String[][] linhas) {
		if (linhas.length == 0) {
			h.append("<p class=\"vazio\">Nenhum registro encontrado.</p>");
			return;
		}
		h.append("<div class=\"rolagem\"><table><thead><tr>");
		for (String c : cabecalho) {
			h.append("<th>").append(esc(c)).append("</th>");
		}
		h.append("<th>Ações</th></tr></thead><tbody>");
		for (String[] l : linhas) {
			h.append("<tr>");
			for (int i = 0; i < cabecalho.length; i++) {
				h.append("<td>").append(esc(l[i])).append("</td>");
			}
			String id = esc(l[0]);
			h.append("<td class=\"acoes\"><a href=\"/pessoas/").append(id).append("/editar\">Editar</a> ")
					.append("<a class=\"perigo\" href=\"/pessoas/").append(id).append("/excluir\">Excluir</a></td></tr>");
		}
		h.append("</tbody></table></div>");
	}

	static String formPessoa(Sessoes.Sessao s, String titulo, String acao, String botao, Map<String, String> v,
			List<UfDTO> ufs) {
		StringBuilder h = new StringBuilder();
		h.append("<div class=\"barra\"><h1>").append(esc(titulo)).append("</h1></div>")
				.append("<form method=\"post\" action=\"").append(esc(acao)).append("\">").append(csrf(s))
				.append("<fieldset><legend>Pessoa</legend>")
				.append(campo("Nome", "nome", v, "maxlength=\"30\""))
				.append(campo("CPF (somente números)", "cpf", v, "maxlength=\"11\" inputmode=\"numeric\""))
				.append(campo("Dt. Nasc. (dd/mm/aaaa)", "nasc", v, "maxlength=\"10\" placeholder=\"dd/mm/aaaa\""))
				.append("<label>Sexo<select name=\"sexo\">")
				.append(opcao("M", "Masculino", "F".equals(v.get("sexo")) ? null : "M"))
				.append(opcao("F", "Feminino", "F".equals(v.get("sexo")) ? "F" : null))
				.append("</select></label></fieldset>")
				.append("<fieldset><legend>Endereço</legend>")
				.append(campo("Logradouro", "logradouro", v, ""))
				.append(campo("Bairro", "bairro", v, ""))
				.append(campo("Cidade", "cidade", v, ""))
				.append(campo("Número", "numero", v, "inputmode=\"numeric\""))
				.append(campo("CEP (somente números)", "cep", v, "inputmode=\"numeric\" maxlength=\"8\""))
				.append("<label>UF<select name=\"uf\">");
		String ufSel = v.get("uf");
		for (UfDTO uf : ufs) {
			String id = String.valueOf(uf.getIdUF());
			h.append(opcao(id, uf.getDescricao(), id.equals(ufSel) ? id : null));
		}
		h.append("</select></label></fieldset>")
				.append("<div class=\"linha\"><button type=\"submit\">").append(esc(botao)).append("</button>")
				.append("<a class=\"btn sec\" href=\"/pessoas\">Cancelar</a></div></form>");
		return h.toString();
	}

	private static String campo(String rotulo, String nome, Map<String, String> v, String extra) {
		return "<label>" + esc(rotulo) + "<input name=\"" + nome + "\" value=\"" + esc(v.get(nome)) + "\" " + extra
				+ "></label>";
	}

	/** {@code selecionado} igual a {@code valor} marca a opção; null não marca. */
	private static String opcao(String valor, String texto, String selecionado) {
		return "<option value=\"" + esc(valor) + "\"" + (valor.equals(selecionado) ? " selected" : "") + ">"
				+ esc(texto) + "</option>";
	}

	static String filtroConsulta(Map<String, String> p) {
		String sexo = p.get("sexo") == null ? "" : p.get("sexo");
		String ordem = "cpf".equals(p.get("ordem")) ? "cpf" : "nome";
		return "<form method=\"get\" action=\"/consulta\"><fieldset><legend>Filtro</legend>"
				+ campo("Nome", "nome", p, "")
				+ campo("CPF", "cpf", p, "inputmode=\"numeric\"")
				+ "<label>Sexo<select name=\"sexo\">"
				+ opcao("", "Todos", sexo) + opcao("M", "Masculino", sexo) + opcao("F", "Feminino", sexo)
				+ "</select></label>"
				+ "<label>Ordenar por<select name=\"ordem\">"
				+ opcao("nome", "Nome", ordem) + opcao("cpf", "CPF", ordem)
				+ "</select></label>"
				+ "<div class=\"linha\"><button type=\"submit\" name=\"buscar\" value=\"1\">Consultar</button></div>"
				+ "</fieldset></form>";
	}
}
