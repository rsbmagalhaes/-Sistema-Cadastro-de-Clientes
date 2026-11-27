package br.sistema.crud.jdbc;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;

import br.sistema.crud.jdbc.util.SenhaUtil;

/**
 * Migracao unica: amplia tb_login.senha para VARCHAR(255) e troca todas as
 * senhas em texto puro por hash PBKDF2. Pode ser executada mais de uma vez
 * (linhas ja convertidas sao ignoradas).
 *
 * Uso: java -cp out:src:conector.jar br.sistema.crud.jdbc.MigrarSenhas
 * Faca backup da tabela antes.
 */
public class MigrarSenhas {

	public static void main(String[] args) throws Exception {
		try (Connection c = ConexaoUtil.getInstance().getConnection()) {
			try (Statement s = c.createStatement()) {
				s.execute("alter table tb_login modify senha varchar(255) not null");
			}

			Map<Integer, String> pendentes = new LinkedHashMap<Integer, String>();
			try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("select id, senha from tb_login")) {
				while (rs.next()) {
					String senha = rs.getString("senha");
					if (senha != null && !SenhaUtil.ehHash(senha)) {
						pendentes.put(rs.getInt("id"), senha);
					}
				}
			}

			c.setAutoCommit(false);
			try (PreparedStatement up = c.prepareStatement("update tb_login set senha = ? where id = ?")) {
				for (Map.Entry<Integer, String> e : pendentes.entrySet()) {
					up.setString(1, SenhaUtil.gerarHash(e.getValue()));
					up.setInt(2, e.getKey());
					up.executeUpdate();
				}
				c.commit();
			} catch (Exception e) {
				c.rollback();
				throw e;
			}
			System.out.println("Senhas convertidas para hash: " + pendentes.size());
		}
	}
}
