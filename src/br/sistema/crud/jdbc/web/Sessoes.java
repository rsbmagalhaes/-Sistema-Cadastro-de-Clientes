package br.sistema.crud.jdbc.web;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.sun.net.httpserver.HttpExchange;

/**
 * Sessões em memória. O identificador viaja num cookie HttpOnly/SameSite=Strict e
 * cada sessão tem um token CSRF próprio, exigido em todo POST.
 */
final class Sessoes {

	private static final String COOKIE = "SID";
	private static final long TTL_MS = 30L * 60 * 1000;
	private static final int MAX_SESSOES = 10000;

	private final SecureRandom random = new SecureRandom();
	private final Map<String, Sessao> mapa = new ConcurrentHashMap<String, Sessao>();

	static final class Sessao {
		private final String id;
		private final String csrf;
		private final String usuario; // null = não autenticado
		private volatile long expira;
		private String flashMsg;
		private boolean flashErro;

		private Sessao(String id, String csrf, String usuario) {
			this.id = id;
			this.csrf = csrf;
			this.usuario = usuario;
			this.expira = System.currentTimeMillis() + TTL_MS;
		}

		boolean logado() {
			return usuario != null;
		}

		String usuario() {
			return usuario;
		}

		String csrf() {
			return csrf;
		}

		boolean csrfValido(String token) {
			return token != null
					&& MessageDigest.isEqual(csrf.getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8));
		}

		synchronized void flash(String msg, boolean erro) {
			this.flashMsg = msg;
			this.flashErro = erro;
		}

		/** Devolve {mensagem, "erro"|"ok"} uma única vez, ou null. */
		synchronized String[] consumirFlash() {
			if (flashMsg == null) {
				return null;
			}
			String[] r = { flashMsg, flashErro ? "erro" : "ok" };
			flashMsg = null;
			return r;
		}
	}

	/** Devolve a sessão do cookie, ou cria uma nova (anônima) e envia o cookie. */
	Sessao obter(HttpExchange ex) {
		long agora = System.currentTimeMillis();
		String id = lerCookie(ex);
		Sessao s = id == null ? null : mapa.get(id);
		if (s != null && s.expira < agora) {
			mapa.remove(id);
			s = null;
		}
		if (s == null) {
			return criar(ex, null);
		}
		s.expira = agora + TTL_MS;
		return s;
	}

	/** Troca o identificador após o login (evita session fixation). */
	Sessao renovar(HttpExchange ex, Sessao antiga, String usuario) {
		mapa.remove(antiga.id);
		return criar(ex, usuario);
	}

	void encerrar(HttpExchange ex, Sessao s) {
		mapa.remove(s.id);
		ex.getResponseHeaders().add("Set-Cookie", COOKIE + "=; Path=/; Max-Age=0; HttpOnly; SameSite=Strict");
	}

	private Sessao criar(HttpExchange ex, String usuario) {
		if (mapa.size() >= MAX_SESSOES) {
			long agora = System.currentTimeMillis();
			for (Map.Entry<String, Sessao> e : mapa.entrySet()) {
				if (e.getValue().expira < agora) {
					mapa.remove(e.getKey());
				}
			}
			if (mapa.size() >= MAX_SESSOES) {
				throw new IllegalStateException("Limite de sessões atingido");
			}
		}
		Sessao s = new Sessao(token(), token(), usuario);
		mapa.put(s.id, s);
		ex.getResponseHeaders().add("Set-Cookie", COOKIE + "=" + s.id + "; Path=/; HttpOnly; SameSite=Strict");
		return s;
	}

	private String token() {
		byte[] b = new byte[32];
		random.nextBytes(b);
		StringBuilder sb = new StringBuilder(64);
		for (byte x : b) {
			sb.append(String.format("%02x", x));
		}
		return sb.toString();
	}

	private String lerCookie(HttpExchange ex) {
		List<String> headers = ex.getRequestHeaders().get("Cookie");
		if (headers == null) {
			return null;
		}
		for (String h : headers) {
			for (String par : h.split(";")) {
				String p = par.trim();
				if (p.startsWith(COOKIE + "=")) {
					return p.substring(COOKIE.length() + 1);
				}
			}
		}
		return null;
	}
}
