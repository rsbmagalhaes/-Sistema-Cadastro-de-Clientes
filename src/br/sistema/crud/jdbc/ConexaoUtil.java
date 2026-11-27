package br.sistema.crud.jdbc;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ResourceBundle;

public class ConexaoUtil {

	private static ResourceBundle config; // Recupera os dados do arquivo config.properties

	private ConexaoUtil() {
		config = ResourceBundle.getBundle("config");
	}

	private static ConexaoUtil conexaoUtil;

	public static synchronized ConexaoUtil getInstance() {
		if (conexaoUtil == null) {
			conexaoUtil = new ConexaoUtil();
		}
		return conexaoUtil;
	}

	public Connection getConnection() throws ClassNotFoundException, SQLException {
		Class.forName(config.getString("br.edu.devmedia.drive.mysql"));
		return DriverManager.getConnection(config.getString("br.edu.devmedia.url.conexao"),
				config.getString("br.edu.devmedia.bd.usuario"), config.getString("br.edu.devmedia.bd.senha"));
	}

}
