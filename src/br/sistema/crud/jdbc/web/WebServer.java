package br.sistema.crud.jdbc.web;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.HttpServer;

/**
 * Ponto de entrada da versão web. Uso: {@code java ... br.sistema.crud.jdbc.web.WebServer [porta]}.
 *
 * Chaves opcionais em config.properties: {@code web.host} (padrão 127.0.0.1) e {@code web.porta} (padrão 8080).
 */
public final class WebServer {

	private WebServer() {
	}

	public static void main(String[] args) throws Exception {
		String host = "127.0.0.1";
		int porta = 8080;
		try {
			ResourceBundle cfg = ResourceBundle.getBundle("config");
			if (cfg.containsKey("web.host")) {
				host = cfg.getString("web.host").trim();
			}
			if (cfg.containsKey("web.porta")) {
				porta = Integer.parseInt(cfg.getString("web.porta").trim());
			}
		} catch (MissingResourceException e) {
			System.err.println("Aviso: config.properties nao encontrado no classpath; usando padroes web "
					+ "(o acesso ao banco vai falhar).");
		}
		if (args.length > 0) {
			porta = Integer.parseInt(args[0]);
		}

		final HttpServer server = HttpServer.create(new InetSocketAddress(host, porta), 0);
		final ExecutorService pool = Executors.newFixedThreadPool(16);
		server.createContext("/", new AppHandler());
		server.setExecutor(pool);
		server.start();
		Runtime.getRuntime().addShutdownHook(new Thread() {
			@Override
			public void run() {
				server.stop(1);
				pool.shutdown();
			}
		});

		System.out.println("Servidor em http://" + host + ":" + porta + "/  (Ctrl+C para parar)");
		if (!InetAddress.getByName(host).isLoopbackAddress()) {
			System.out.println("ATENCAO: sem HTTPS a senha trafega em texto claro. "
					+ "Publique fora desta maquina apenas atras de um proxy TLS.");
		}
	}
}
