package com.avandesk.api.usuario.service;

import com.avandesk.api.core.exception.RegraNegocioException;
import com.avandesk.api.core.exception.TokenVerificacaoInvalidoException;
import com.avandesk.api.core.exception.TokenVerificacaoInvalidoException.Motivo;
import com.avandesk.api.usuario.entity.TokenRecuperacaoSenha;
import com.avandesk.api.usuario.entity.Usuario;
import com.avandesk.api.usuario.repository.TokenRecuperacaoSenhaRepository;
import com.avandesk.api.usuario.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class RecuperacaoSenhaService {

    static final Duration VALIDADE_TOKEN = Duration.ofHours(1);
    static final Duration INTERVALO_REENVIO = Duration.ofSeconds(60);
    private static final String DOMINIO_PADRAO = "@lumen.local";

    private final TokenRecuperacaoSenhaRepository tokenRepository;
    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher publicadorDeEventos;

    @Transactional
    public void solicitar(String usuarioOuEmail) {
        String emailNormalizado = normalizarUsuarioOuEmail(usuarioOuEmail);
        if (emailNormalizado.isEmpty()) {
            return;
        }
        usuarioRepository.findByEmail(emailNormalizado)
            .filter(Usuario::podeEntrar)
            .filter(this::passouOIntervaloDeReenvio)
            .ifPresent(this::emitirToken);
    }

    @Transactional(noRollbackFor = TokenVerificacaoInvalidoException.class)
    public void redefinir(String token, String novaSenha) {
        List<String> pendencias = PoliticaSenhaForte.pendencias(novaSenha);
        if (!pendencias.isEmpty()) {
            throw new RegraNegocioException(
                "A nova senha precisa " + String.join(", ", pendencias) + ".");
        }

        TokenRecuperacaoSenha recuperacao = tokenRepository
            .travarPorHash(TokenVerificacaoService.hash(token.trim()))
            .orElseThrow(() -> new TokenVerificacaoInvalidoException(Motivo.TOKEN_INVALIDO,
                "Link de recuperação inválido. Confira se copiou o endereço inteiro ou solicite um novo link."));

        Instant agora = Instant.now();
        if (recuperacao.utilizado()) {
            throw new TokenVerificacaoInvalidoException(Motivo.TOKEN_UTILIZADO,
                "Este link de recuperação já foi utilizado. Caso precise, solicite um novo link.");
        }
        if (recuperacao.revogado()) {
            throw new TokenVerificacaoInvalidoException(Motivo.TOKEN_SUBSTITUIDO,
                "Este link foi substituído por um mais recente. Use o último e-mail enviado.");
        }
        if (recuperacao.expiradoEm(agora)) {
            throw new TokenVerificacaoInvalidoException(Motivo.TOKEN_EXPIRADO,
                "Este link de recuperação expirou. Solicite um novo link na tela de login.");
        }

        Usuario usuario = recuperacao.getUsuario();
        if (!usuario.podeEntrar()) {
            throw new TokenVerificacaoInvalidoException(Motivo.TOKEN_INVALIDO,
                "Esta conta não está ativa para redefinição de senha.");
        }

        recuperacao.marcarUtilizado(agora);
        usuario.setSenhaHash(passwordEncoder.encode(novaSenha));
    }

    private void emitirToken(Usuario usuario) {
        Instant agora = Instant.now();
        tokenRepository.abertosDoUsuario(usuario.getId()).forEach(t -> t.revogar(agora));
        String tokenBruto = TokenVerificacaoService.novoToken();
        Instant expiraEm = agora.plus(VALIDADE_TOKEN);
        tokenRepository.save(new TokenRecuperacaoSenha(
            usuario, TokenVerificacaoService.hash(tokenBruto), agora, expiraEm));
        publicadorDeEventos.publishEvent(new RecuperacaoSenhaSolicitada(
            usuario.getId(), usuario.getNome(), usuario.getEmail(), tokenBruto, expiraEm));
    }

    private boolean passouOIntervaloDeReenvio(Usuario usuario) {
        return tokenRepository.findFirstByUsuarioIdOrderByCriadoEmDesc(usuario.getId())
            .map(ultimo -> !ultimo.getCriadoEm().plus(INTERVALO_REENVIO).isAfter(Instant.now()))
            .orElse(true);
    }

    static String normalizarUsuarioOuEmail(String valor) {
        if (valor == null) {
            return "";
        }
        String limpo = valor.trim().toLowerCase(Locale.ROOT);
        if (limpo.isEmpty()) {
            return "";
        }
        return limpo.contains("@") ? limpo : limpo + DOMINIO_PADRAO;
    }
}
