package br.sistema.crud.jdbc.bo;

import br.sistema.crud.jdbc.dao.LoginDAO;
import br.sistema.crud.jdbc.dto.LoginDTO;
import br.sistema.crud.jdbc.exception.NegocioException;

public class LoginBO {

	public boolean logar(LoginDTO loginDTO) throws NegocioException {
		if (loginDTO.getNome() == null || "".equals(loginDTO.getNome().trim())) {
			throw new NegocioException("Login obrigatorio");
		}
		if (loginDTO.getSenha() == null || "".equals(loginDTO.getSenha())) {
			throw new NegocioException("Senha obrigatoria");
		}

		try {
			return new LoginDAO().logar(loginDTO);
		} catch (Exception e) {
			throw new NegocioException(e.getMessage(), e);
		}
	}

}
