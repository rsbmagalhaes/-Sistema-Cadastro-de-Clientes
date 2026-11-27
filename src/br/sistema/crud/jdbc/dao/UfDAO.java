package br.sistema.crud.jdbc.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import br.sistema.crud.jdbc.ConexaoUtil;
import br.sistema.crud.jdbc.dto.UfDTO;
import br.sistema.crud.jdbc.exception.PersistenciaExcpetion;

public class UfDAO {

	public List<UfDTO> listaEstado() throws PersistenciaExcpetion {
		try (Connection connection = ConexaoUtil.getInstance().getConnection()) {
			return listaEstado(connection);
		} catch (Exception e) {
			throw new PersistenciaExcpetion(e.getMessage(), e);
		}
	}

	/**
	 * Lista as UFs usando uma conexao ja aberta (nao a fecha).
	 */
	List<UfDTO> listaEstado(Connection connection) throws SQLException {
		List<UfDTO> lista = new ArrayList<UfDTO>();
		try (PreparedStatement statement = connection.prepareStatement("select * from tb_uf order by id_uf");
				ResultSet resultado = statement.executeQuery()) {
			while (resultado.next()) {
				UfDTO ufDTO = new UfDTO();
				ufDTO.setIdUF(resultado.getInt(1));
				ufDTO.setSiglaUF(resultado.getString(2));
				ufDTO.setDescrcao(resultado.getString(3));
				lista.add(ufDTO);
			}
		}
		return lista;
	}

}
