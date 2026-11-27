package br.sistema.crud.jdbc.dao;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import br.sistema.crud.jdbc.ConexaoUtil;
import br.sistema.crud.jdbc.dto.LoginDTO;
import br.sistema.crud.jdbc.exception.PersistenciaExcpetion;
import br.sistema.crud.jdbc.util.SenhaUtil;

public class LoginDAO {

	/**
	 * Valida o login. A senha e verificada contra o hash gravado em tb_login.senha.
	 * Valores antigos em texto puro ainda sao aceitos e, se o login der certo, sao
	 * regravados como hash (use MigrarSenhas para converter toda a tabela de uma vez).
	 */
	public boolean logar(LoginDTO loginDTO) throws PersistenciaExcpetion {
		String sql = "select id, senha from tb_login where nome = ?";
		try (Connection connection = ConexaoUtil.getInstance().getConnection();
				PreparedStatement statement = connection.prepareStatement(sql)) {
			statement.setString(1, loginDTO.getNome());
			try (ResultSet rs = statement.executeQuery()) {
				while (rs.next()) {
					String armazenado = rs.getString("senha");
					if (SenhaUtil.ehHash(armazenado)) {
						if (SenhaUtil.verificar(loginDTO.getSenha(), armazenado)) {
							return true;
						}
					} else if (iguais(loginDTO.getSenha(), armazenado)) {
						atualizarParaHash(connection, rs.getInt("id"), loginDTO.getSenha());
						return true;
					}
				}
				return false;
			}
		} catch (Exception e) {
			throw new PersistenciaExcpetion(e.getMessage(), e);
		}
	}

	private static boolean iguais(String informada, String armazenada) {
		if (informada == null || armazenada == null) {
			return false;
		}
		return MessageDigest.isEqual(informada.getBytes(StandardCharsets.UTF_8),
				armazenada.getBytes(StandardCharsets.UTF_8));
	}

	/** Falha aqui (ex.: coluna senha pequena demais) nao impede o login; rode MigrarSenhas. */
	private void atualizarParaHash(Connection connection, int id, String senha) {
		try (PreparedStatement up = connection.prepareStatement("update tb_login set senha = ? where id = ?")) {
			up.setString(1, SenhaUtil.gerarHash(senha));
			up.setInt(2, id);
			up.executeUpdate();
		} catch (Exception e) {
			System.err.println("Aviso: nao foi possivel gravar o hash da senha (" + e.getMessage()
					+ "). Execute br.sistema.crud.jdbc.MigrarSenhas.");
		}
	}

}
