package br.sistema.crud.jdbc.bo;

import java.text.DateFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.List;

import br.sistema.crud.jdbc.dao.PessoaDAO;
import br.sistema.crud.jdbc.dto.EnderecoDTO;
import br.sistema.crud.jdbc.dto.PessoaDTO;
import br.sistema.crud.jdbc.exception.NegocioException;
import br.sistema.crud.jdbc.exception.ValidacaoException;

public class PessoaBO {

	private DateFormat dateFormat = new SimpleDateFormat("dd/MM/yyyy");

	public PessoaBO() {
		dateFormat.setLenient(false);
	}

	public void cadastrar(PessoaDTO pessoaDTO) throws NegocioException {
		try {
			PessoaDAO pessoaDAO = new PessoaDAO();
			pessoaDAO.inserir(pessoaDTO);
		} catch (Exception exception) {
			exception.printStackTrace();
			throw new NegocioException(exception.getMessage());
		}
	}

	public void atualizar(PessoaDTO pessoaDTO) throws NegocioException {
		try {
			new PessoaDAO().atualizar(pessoaDTO);
		} catch (Exception exception) {
			throw new NegocioException(exception.getMessage());
		}
	}

	/**
	 * Lista todas as pessoas. Colunas: Id, Nome, CPF, Sexo, Dt. Nasc., Logradouro, CEP, UF, ALTER, DEL.
	 * A lista {@code idsPessoas} e limpa e preenchida na mesma ordem das linhas retornadas.
	 */
	public String[][] listagem(List<Integer> idsPessoas) throws NegocioException {
		int numCols = 10;
		String[][] listaRetorno = null;
		try {
			PessoaDAO pessoaDAO = new PessoaDAO();

			List<PessoaDTO> lista = pessoaDAO.listarTodos();
			listaRetorno = new String[lista.size()][numCols];
			idsPessoas.clear();

			for (int i = 0; i < lista.size(); i++) {
				PessoaDTO pessoa = lista.get(i);
				EnderecoDTO enderecoDTO = pessoa.getEnderecoDTO();
				listaRetorno[i][0] = pessoa.getIdPessoa().toString();
				idsPessoas.add(pessoa.getIdPessoa());
				listaRetorno[i][1] = pessoa.getNome();
				listaRetorno[i][2] = pessoa.getCpf().toString();
				listaRetorno[i][3] = pessoa.getSexo() == 'M' ? "Masculino" : "Feminino";
				listaRetorno[i][4] = dateFormat.format(pessoa.getDtNascimento());
				if (enderecoDTO != null) {
					listaRetorno[i][5] = enderecoDTO.getLogadouro();
					listaRetorno[i][6] = enderecoDTO.getCep() == null ? "" : enderecoDTO.getCep().toString();
					listaRetorno[i][7] = enderecoDTO.getUfDTO() == null ? "" : enderecoDTO.getUfDTO().getSiglaUF();
				}
				listaRetorno[i][8] = "ALTER";
				listaRetorno[i][9] = "DEL";
			}
		} catch (Exception exception) {
			throw new NegocioException(exception.getMessage());
		}
		return listaRetorno;
	}

	public boolean validaNome(String nome) throws ValidacaoException {
		if (nome == null || nome.equals("")) {
			throw new ValidacaoException("Campo nome é obrigatório!");
		} else if (nome.length() > 30) {
			throw new ValidacaoException("Campo nome comporta no máximo 30 chars!");
		}
		return true;
	}

	public boolean validaCpf(String cpf) throws ValidacaoException {
		if (cpf == null || cpf.equals("")) {
			throw new ValidacaoException("Campo CPF é obrigatório!");
		} else if (cpf.length() != 11) {
			throw new ValidacaoException("Campo CPF deve ter 11 dígitos!");
		} else {
			for (char digito : cpf.toCharArray()) {
				if (!Character.isDigit(digito)) {
					throw new ValidacaoException("Campo CPF é somente numérico!");
				}
			}
		}
		return true;
	}

	public boolean validaEndereco(EnderecoDTO enderecoDTO) throws ValidacaoException {
		if (enderecoDTO.getLogadouro() == null || enderecoDTO.getLogadouro().equals("")) {
			throw new ValidacaoException("Campo Logradouro é obrigatório!");
		} else if (enderecoDTO.getBairro() == null || enderecoDTO.getBairro().equals("")) {
			throw new ValidacaoException("Bairro Obrigatorio");
		} else if (enderecoDTO.getCidade() == null || enderecoDTO.getCidade().equals("")) {
			throw new ValidacaoException("Cidade Obrigatoria");
		} else if (enderecoDTO.getNumero() == null || enderecoDTO.getNumero().longValue() == 0L) {
			throw new ValidacaoException("Numero Obrigatorio");
		} else if (enderecoDTO.getCep() == null || enderecoDTO.getCep().intValue() == 0) {
			throw new ValidacaoException("CEP Obrigatorio");
		} else if (enderecoDTO.getUfDTO() == null || enderecoDTO.getUfDTO().getIdUF() == null) {
			throw new ValidacaoException("UF Obrigatoria");
		}
		return true;
	}

	public boolean validaDtNasc(String dtNasc) throws ValidacaoException {
		if (dtNasc == null || dtNasc.equals("")) {
			throw new ValidacaoException("Campo Dt. Nasc. é obrigatório!");
		}
		try {
			dateFormat.parse(dtNasc);
		} catch (ParseException e) {
			throw new ValidacaoException("Formato inválido de data!");
		}
		return true;
	}

	/**
	 * Consulta com filtros. Colunas: Id, Nome, CPF, Endereço, Sexo, Dt. Nasc.
	 *
	 * @param sexo 'M', 'F' ou {@code null} para qualquer sexo.
	 */
	public String[][] listaConsulta(String nome, Long cpf, Character sexo, String orderBy) throws NegocioException {
		int numCols = 6;
		String[][] listaRetorno = null;
		try {
			PessoaDAO pessoaDAO = new PessoaDAO();

			List<PessoaDTO> lista = pessoaDAO.filtraPessoa(nome, cpf, sexo == null ? null : String.valueOf(sexo), orderBy);
			listaRetorno = new String[lista.size()][numCols];

			for (int i = 0; i < lista.size(); i++) {
				PessoaDTO pessoa = lista.get(i);
				EnderecoDTO enderecoDTO = pessoa.getEnderecoDTO();
				listaRetorno[i][0] = pessoa.getIdPessoa().toString();
				listaRetorno[i][1] = pessoa.getNome();
				listaRetorno[i][2] = pessoa.getCpf().toString();
				listaRetorno[i][3] = enderecoDTO == null ? "" : enderecoDTO.getLogadouro();
				listaRetorno[i][4] = pessoa.getSexo() == 'M' ? "Masculino" : "Feminino";
				listaRetorno[i][5] = dateFormat.format(pessoa.getDtNascimento());
			}
		} catch (Exception exception) {
			throw new NegocioException(exception.getMessage());
		}
		return listaRetorno;
	}

	/** Remove a pessoa e o seu endereço (na mesma transação). */
	public void removePessoa(Integer idPessoa) throws NegocioException {
		try {
			new PessoaDAO().deletar(idPessoa);
		} catch (Exception exception) {
			throw new NegocioException(exception.getMessage());
		}
	}

	public void removeTudo() throws NegocioException {
		try {
			new PessoaDAO().deletarTudo();
		} catch (Exception e) {
			throw new NegocioException(e.getMessage());
		}
	}

	public PessoaDTO buscaPorId(Integer idPessoa) throws NegocioException {
		try {
			return new PessoaDAO().buscarPorId(idPessoa);
		} catch (Exception e) {
			throw new NegocioException(e.getMessage(), e);
		}
	}

}
