package br.sistema.crud.jdbc.util;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Hash de senhas com PBKDF2-HMAC-SHA256 (nativo do JDK) e salt aleatorio.
 * Formato armazenado: pbkdf2$iteracoes$salt(base64)$hash(base64)
 */
public final class SenhaUtil {

	private static final String PREFIXO = "pbkdf2$";
	private static final String ALGORITMO = "PBKDF2WithHmacSHA256";
	private static final int ITERACOES = 120000;
	private static final int TAMANHO_SALT = 16;
	private static final int TAMANHO_HASH_BITS = 256;
	private static final SecureRandom RANDOM = new SecureRandom();

	private SenhaUtil() {
	}

	public static boolean ehHash(String armazenado) {
		return armazenado != null && armazenado.startsWith(PREFIXO);
	}

	public static String gerarHash(String senha) {
		byte[] salt = new byte[TAMANHO_SALT];
		RANDOM.nextBytes(salt);
		byte[] hash = derivar(senha, salt, ITERACOES);
		Base64.Encoder enc = Base64.getEncoder();
		return PREFIXO + ITERACOES + "$" + enc.encodeToString(salt) + "$" + enc.encodeToString(hash);
	}

	/** Compara a senha informada com um valor no formato de {@link #gerarHash(String)}. */
	public static boolean verificar(String senha, String armazenado) {
		if (!ehHash(armazenado)) {
			return false;
		}
		try {
			String[] p = armazenado.split("\\$");
			if (p.length != 4) {
				return false;
			}
			int iteracoes = Integer.parseInt(p[1]);
			byte[] salt = Base64.getDecoder().decode(p[2]);
			byte[] esperado = Base64.getDecoder().decode(p[3]);
			return MessageDigest.isEqual(esperado, derivar(senha, salt, iteracoes));
		} catch (RuntimeException e) {
			return false;
		}
	}

	private static byte[] derivar(String senha, byte[] salt, int iteracoes) {
		PBEKeySpec spec = new PBEKeySpec(senha.toCharArray(), salt, iteracoes, TAMANHO_HASH_BITS);
		try {
			return SecretKeyFactory.getInstance(ALGORITMO).generateSecret(spec).getEncoded();
		} catch (Exception e) {
			throw new IllegalStateException("PBKDF2 indisponivel", e);
		} finally {
			spec.clearPassword();
		}
	}
}
