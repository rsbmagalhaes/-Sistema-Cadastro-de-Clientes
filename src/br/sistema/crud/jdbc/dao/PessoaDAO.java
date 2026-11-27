package br.sistema.crud.jdbc.dao;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import br.sistema.crud.jdbc.ConexaoUtil;
import br.sistema.crud.jdbc.dto.EnderecoDTO;
import br.sistema.crud.jdbc.dto.PessoaDTO;
import br.sistema.crud.jdbc.dto.UfDTO;
import br.sistema.crud.jdbc.exception.PersistenciaExcpetion;

public class PessoaDAO implements GenericoDAO<PessoaDTO> {

	/** Pessoa + endereco numa unica consulta (evita N+1). */
	private static final String SELECT_PESSOA_ENDERECO =
			"SELECT P.ID_PESSOA, P.NOME, P.CPF, P.SEXO, P.DT_NASC, " +
			"E.ID_ENDERECO, E.LOGADOURO, E.BAIRRO, E.CIDADE, E.NUMERO, E.CEP, E.COD_UF " +
			"FROM TB_PESSOA P LEFT JOIN TB_ENDERECO E ON E.ID_ENDERECO = P.COD_ENDERECO";

	@Override
	public void inserir(PessoaDTO pessoaDTO) throws PersistenciaExcpetion {
		try (Connection connection = ConexaoUtil.getInstance().getConnection()) {
			connection.setAutoCommit(false);
			try {
				int chaveEnd = insereEndereco(connection, pessoaDTO.getEnderecoDTO());

				String sql = "INSERT INTO TB_PESSOA(NOME, CPF, SEXO, DT_NASC, COD_ENDERECO) " +
						"VALUES(?, ?, ?, ?, ?)";
				try (PreparedStatement statement = connection.prepareStatement(sql)) {
					statement.setString(1, pessoaDTO.getNome());
					statement.setLong(2, pessoaDTO.getCpf());
					statement.setString(3, String.valueOf(pessoaDTO.getSexo()));
					statement.setDate(4, new Date(pessoaDTO.getDtNascimento().getTime()));
					statement.setInt(5, chaveEnd);
					statement.executeUpdate();
				}
				connection.commit();
			} catch (SQLException | RuntimeException e) {
				rollback(connection);
				throw e;
			}
		} catch (Exception e) {
			throw new PersistenciaExcpetion(e.getMessage(), e);
		}
	}

	private int insereEndereco(Connection connection, EnderecoDTO enderecoDTO) throws SQLException {
		String sql = "INSERT INTO TB_ENDERECO(LOGADOURO, BAIRRO, CIDADE, NUMERO, CEP, COD_UF) " +
				"VALUES(?, ?, ?, ?, ?, ?)";
		try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
			statement.setString(1, enderecoDTO.getLogadouro());
			statement.setString(2, enderecoDTO.getBairro());
			statement.setString(3, enderecoDTO.getCidade());
			statement.setLong(4, enderecoDTO.getNumero());
			statement.setInt(5, enderecoDTO.getCep());
			statement.setInt(6, enderecoDTO.getUfDTO().getIdUF());
			statement.executeUpdate();
			try (ResultSet result = statement.getGeneratedKeys()) {
				if (result.next()) {
					return result.getInt(1);
				}
			}
		}
		throw new SQLException("Nao foi possivel obter o id do endereco inserido.");
	}

	@Override
	public void atualizar(PessoaDTO pessoaDTO) throws PersistenciaExcpetion {
		try (Connection connection = ConexaoUtil.getInstance().getConnection()) {
			connection.setAutoCommit(false);
			try {
				String sql = "UPDATE TB_PESSOA " +
						" SET NOME = ?, " +
						" CPF = ?," +
						" SEXO = ?," +
						" DT_NASC = ? " +
						" WHERE ID_PESSOA = ?";
				try (PreparedStatement statement = connection.prepareStatement(sql)) {
					statement.setString(1, pessoaDTO.getNome());
					statement.setLong(2, pessoaDTO.getCpf());
					statement.setString(3, String.valueOf(pessoaDTO.getSexo()));
					statement.setDate(4, new Date(pessoaDTO.getDtNascimento().getTime()));
					statement.setInt(5, pessoaDTO.getIdPessoa());
					statement.executeUpdate();
				}
				atualizaEndereco(connection, pessoaDTO.getEnderecoDTO());
				connection.commit();
			} catch (SQLException | RuntimeException e) {
				rollback(connection);
				throw e;
			}
		} catch (Exception e) {
			throw new PersistenciaExcpetion(e.getMessage(), e);
		}
	}

	private void atualizaEndereco(Connection connection, EnderecoDTO enderecoDTO) throws SQLException {
		String sql = "UPDATE TB_ENDERECO " +
				" SET LOGADOURO =  ?," +
				" BAIRRO = ?," +
				" CIDADE = ?," +
				" NUMERO = ?," +
				" CEP = ?," +
				" COD_UF = ?" +
				" WHERE ID_ENDERECO = ? ";
		try (PreparedStatement statement = connection.prepareStatement(sql)) {
			statement.setString(1, enderecoDTO.getLogadouro());
			statement.setString(2, enderecoDTO.getBairro());
			statement.setString(3, enderecoDTO.getCidade());
			statement.setLong(4, enderecoDTO.getNumero());
			statement.setInt(5, enderecoDTO.getCep());
			statement.setInt(6, enderecoDTO.getUfDTO().getIdUF());
			statement.setInt(7, enderecoDTO.getIdEndereco());
			statement.executeUpdate();
		}
	}

	/**
	 * Remove a pessoa e o endereco associado, na mesma transacao.
	 */
	@Override
	public void deletar(Integer idPessoa) throws PersistenciaExcpetion {
		try (Connection connection = ConexaoUtil.getInstance().getConnection()) {
			connection.setAutoCommit(false);
			try {
				Integer codEndereco = null;
				try (PreparedStatement statement = connection.prepareStatement(
						"SELECT COD_ENDERECO FROM TB_PESSOA WHERE ID_PESSOA = ?")) {
					statement.setInt(1, idPessoa);
					try (ResultSet resultSet = statement.executeQuery()) {
						if (resultSet.next()) {
							int cod = resultSet.getInt(1);
							if (!resultSet.wasNull()) {
								codEndereco = cod;
							}
						}
					}
				}

				try (PreparedStatement statement = connection.prepareStatement(
						"DELETE FROM TB_PESSOA WHERE ID_PESSOA = ?")) {
					statement.setInt(1, idPessoa);
					statement.executeUpdate();
				}

				if (codEndereco != null) {
					try (PreparedStatement statement = connection.prepareStatement(
							"DELETE FROM TB_ENDERECO WHERE ID_ENDERECO = ?")) {
						statement.setInt(1, codEndereco);
						statement.executeUpdate();
					}
				}
				connection.commit();
			} catch (SQLException | RuntimeException e) {
				rollback(connection);
				throw e;
			}
		} catch (Exception e) {
			throw new PersistenciaExcpetion(e.getMessage(), e);
		}
	}

	/**
	 * Remove todas as pessoas e os enderecos que ficaram sem pessoa, na mesma transacao.
	 */
	public void deletarTudo() throws PersistenciaExcpetion {
		try (Connection connection = ConexaoUtil.getInstance().getConnection()) {
			connection.setAutoCommit(false);
			try {
				try (PreparedStatement statement = connection.prepareStatement("DELETE FROM TB_PESSOA")) {
					statement.executeUpdate();
				}
				try (PreparedStatement statement = connection.prepareStatement(
						"DELETE FROM TB_ENDERECO WHERE ID_ENDERECO NOT IN " +
						"(SELECT COD_ENDERECO FROM TB_PESSOA WHERE COD_ENDERECO IS NOT NULL)")) {
					statement.executeUpdate();
				}
				connection.commit();
			} catch (SQLException | RuntimeException e) {
				rollback(connection);
				throw e;
			}
		} catch (Exception e) {
			throw new PersistenciaExcpetion(e.getMessage(), e);
		}
	}

	@Override
	public List<PessoaDTO> listarTodos() throws PersistenciaExcpetion {
		return consultar(SELECT_PESSOA_ENDERECO, new ArrayList<String>());
	}

	@Override
	public PessoaDTO buscarPorId(Integer id) throws PersistenciaExcpetion {
		List<String> params = new ArrayList<String>();
		params.add(String.valueOf(id));
		List<PessoaDTO> lista = consultar(SELECT_PESSOA_ENDERECO + " WHERE P.ID_PESSOA = ?", params);
		return lista.isEmpty() ? null : lista.get(0);
	}

	/**
	 * Filtra pessoas. Parametros nulos/vazios sao ignorados.
	 *
	 * @param orderBy "nome" ou "cpf" (qualquer outro valor e rejeitado).
	 */
	public List<PessoaDTO> filtraPessoa(String nome, Long cpf, String sexo, String orderBy) throws PersistenciaExcpetion {
		String colunaOrdem = colunaOrdenacao(orderBy);

		List<String> filtros = new ArrayList<String>();
		List<String> valores = new ArrayList<String>();
		if (nome != null && !nome.isEmpty()) {
			filtros.add("P.NOME LIKE ?");
			valores.add("%" + nome + "%");
		}
		if (cpf != null) {
			filtros.add("P.CPF LIKE ?");
			valores.add("%" + cpf + "%");
		}
		if (sexo != null && !sexo.isEmpty()) {
			filtros.add("P.SEXO = ?");
			valores.add(sexo);
		}

		StringBuilder sql = new StringBuilder(SELECT_PESSOA_ENDERECO);
		for (int i = 0; i < filtros.size(); i++) {
			sql.append(i == 0 ? " WHERE " : " AND ").append(filtros.get(i));
		}
		sql.append(" ORDER BY P.").append(colunaOrdem);

		return consultar(sql.toString(), valores);
	}

	private String colunaOrdenacao(String orderBy) throws PersistenciaExcpetion {
		if (orderBy == null || "nome".equalsIgnoreCase(orderBy)) {
			return "NOME";
		}
		if ("cpf".equalsIgnoreCase(orderBy)) {
			return "CPF";
		}
		throw new PersistenciaExcpetion("Ordenacao invalida: " + orderBy);
	}

	private List<PessoaDTO> consultar(String sql, List<String> params) throws PersistenciaExcpetion {
		List<PessoaDTO> lista = new ArrayList<PessoaDTO>();
		try (Connection connection = ConexaoUtil.getInstance().getConnection()) {
			Map<Integer, UfDTO> ufs = new HashMap<Integer, UfDTO>();
			for (UfDTO uf : new UfDAO().listaEstado(connection)) {
				ufs.put(uf.getIdUF(), uf);
			}

			try (PreparedStatement statement = connection.prepareStatement(sql)) {
				for (int i = 0; i < params.size(); i++) {
					statement.setString(i + 1, params.get(i));
				}
				try (ResultSet resultSet = statement.executeQuery()) {
					while (resultSet.next()) {
						lista.add(mapeiaPessoa(resultSet, ufs));
					}
				}
			}
		} catch (Exception e) {
			throw new PersistenciaExcpetion(e.getMessage(), e);
		}
		return lista;
	}

	private PessoaDTO mapeiaPessoa(ResultSet resultSet, Map<Integer, UfDTO> ufs) throws SQLException {
		PessoaDTO pessoaDTO = new PessoaDTO();
		pessoaDTO.setIdPessoa(resultSet.getInt("ID_PESSOA"));
		pessoaDTO.setNome(resultSet.getString("NOME"));
		pessoaDTO.setCpf(resultSet.getLong("CPF"));
		pessoaDTO.setSexo(resultSet.getString("SEXO").charAt(0));
		pessoaDTO.setDtNascimento(resultSet.getDate("DT_NASC"));

		int idEndereco = resultSet.getInt("ID_ENDERECO");
		if (!resultSet.wasNull()) {
			EnderecoDTO enderecoDTO = new EnderecoDTO();
			enderecoDTO.setIdEndereco(idEndereco);
			enderecoDTO.setLogradouro(resultSet.getString("LOGADOURO"));
			enderecoDTO.setBairro(resultSet.getString("BAIRRO"));
			enderecoDTO.setCidade(resultSet.getString("CIDADE"));
			enderecoDTO.setNumero(resultSet.getLong("NUMERO"));
			enderecoDTO.setCep(resultSet.getInt("CEP"));
			enderecoDTO.setUfDTO(ufs.get(resultSet.getInt("COD_UF")));
			pessoaDTO.setEnderecoDTO(enderecoDTO);
		}
		return pessoaDTO;
	}

	private void rollback(Connection connection) {
		try {
			connection.rollback();
		} catch (SQLException e) {
			e.printStackTrace();
		}
	}

}
