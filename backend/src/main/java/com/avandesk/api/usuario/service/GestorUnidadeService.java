package com.avandesk.api.usuario.service;

import com.avandesk.api.core.exception.ConflitoException;
import com.avandesk.api.core.exception.RecursoNaoEncontradoException;
import com.avandesk.api.unidade.entity.Unidade;
import com.avandesk.api.unidade.service.UnidadeService;
import com.avandesk.api.usuario.dto.GestorUnidadeCadastradoResponse;
import com.avandesk.api.usuario.dto.GestorUnidadeRequest;
import com.avandesk.api.usuario.dto.GestorUnidadeResponse;
import com.avandesk.api.usuario.entity.PerfilUsuario;
import com.avandesk.api.usuario.entity.StatusConta;
import com.avandesk.api.usuario.entity.Usuario;
import com.avandesk.api.usuario.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Gestão de Gestores de Unidade pela Liderança de TI (HU23).
 * Garante vínculo obrigatório com uma unidade ativa e emissão de senha temporária.
 */
@Service
@RequiredArgsConstructor
public class GestorUnidadeService {

    private final UsuarioRepository usuarioRepository;
    private final UnidadeService unidadeService;
    private final UsuarioService usuarioService;
    private final PasswordEncoder passwordEncoder;
    private final GeradorSenhaTemporaria geradorSenhaTemporaria;

    @Transactional(readOnly = true)
    public List<GestorUnidadeResponse> listar(Boolean ativo) {
        List<Usuario> gestores = ativo == null
            ? usuarioRepository.findWithUnidadeByPerfilOrderByNomeAsc(PerfilUsuario.GESTOR_UNIDADE)
            : usuarioRepository.findWithUnidadeByPerfilAndAtivoOrderByNomeAsc(PerfilUsuario.GESTOR_UNIDADE, ativo);
        return gestores.stream().map(GestorUnidadeResponse::de).toList();
    }

    @Transactional
    public GestorUnidadeCadastradoResponse cadastrar(GestorUnidadeRequest request) {
        String email = usuarioService.normalizarEmail(request.email());
        if (usuarioRepository.existsByEmail(email)) {
            throw new ConflitoException("Já existe um usuário com o e-mail %s.".formatted(email));
        }
        Unidade unidade = unidadeService.obterAtivaParaNovoChamado(request.unidadeId());
        String senhaTemporaria = geradorSenhaTemporaria.gerar();

        Usuario gestor = new Usuario();
        gestor.setNome(request.nome().trim());
        gestor.setEmail(email);
        gestor.setSenhaHash(passwordEncoder.encode(senhaTemporaria));
        gestor.setPerfil(PerfilUsuario.GESTOR_UNIDADE);
        gestor.setStatusConta(StatusConta.ATIVA);
        gestor.setAtivo(true);
        gestor.setUnidade(unidade);
        usuarioRepository.save(gestor);

        return new GestorUnidadeCadastradoResponse(GestorUnidadeResponse.de(gestor), senhaTemporaria);
    }

    @Transactional
    public GestorUnidadeResponse editar(UUID id, GestorUnidadeRequest request) {
        Usuario gestor = buscarGestor(id);
        String email = usuarioService.normalizarEmail(request.email());
        if (usuarioRepository.existsByEmailAndIdNot(email, id)) {
            throw new ConflitoException("Já existe um usuário com o e-mail %s.".formatted(email));
        }
        Unidade unidade = unidadeService.obterAtivaParaNovoChamado(request.unidadeId());

        gestor.setNome(request.nome().trim());
        gestor.setEmail(email);
        gestor.setUnidade(unidade);
        return GestorUnidadeResponse.de(gestor);
    }

    @Transactional
    public GestorUnidadeResponse desativar(UUID id) {
        Usuario gestor = buscarGestor(id);
        gestor.setAtivo(false);
        return GestorUnidadeResponse.de(gestor);
    }

    @Transactional
    public GestorUnidadeResponse reativar(UUID id) {
        Usuario gestor = buscarGestor(id);
        gestor.setAtivo(true);
        return GestorUnidadeResponse.de(gestor);
    }

    private Usuario buscarGestor(UUID id) {
        return usuarioRepository.findById(id)
            .filter(u -> u.getPerfil() == PerfilUsuario.GESTOR_UNIDADE)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Gestor de unidade não encontrado."));
    }
}
