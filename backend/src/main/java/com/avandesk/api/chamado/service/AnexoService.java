package com.avandesk.api.chamado.service;

import com.avandesk.api.chamado.domain.TipoAnexoPermitido;
import com.avandesk.api.chamado.domain.ValidadorAnexo;
import com.avandesk.api.chamado.dto.AnexoConteudo;
import com.avandesk.api.chamado.dto.AnexoResponse;
import com.avandesk.api.chamado.entity.Anexo;
import com.avandesk.api.chamado.entity.Chamado;
import com.avandesk.api.chamado.entity.TipoEvento;
import com.avandesk.api.chamado.port.AnexoStoragePort;
import com.avandesk.api.chamado.repository.AnexoRepository;
import com.avandesk.api.chamado.repository.ChamadoRepository;
import com.avandesk.api.core.exception.OperacaoNaoPermitidaException;
import com.avandesk.api.core.exception.RecursoNaoEncontradoException;
import com.avandesk.api.usuario.entity.PerfilUsuario;
import com.avandesk.api.usuario.entity.Usuario;
import com.avandesk.api.usuario.service.UsuarioLogadoService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Casos de uso de anexos de chamados (HU21 / RN01 / RN06 / M12).
 * Depende apenas da porta {@link AnexoStoragePort} (Inversão de Dependência - DIP).
 */
@Service
@RequiredArgsConstructor
public class AnexoService {

    private final AnexoRepository anexoRepository;
    private final ChamadoRepository chamadoRepository;
    private final AnexoStoragePort anexoStoragePort;
    private final EventoHistoricoService eventoHistoricoService;
    private final UsuarioLogadoService usuarioLogadoService;

    @Transactional
    public AnexoResponse upload(UUID chamadoId, String nomeOriginal, byte[] conteudo) {
        Chamado chamado = chamadoRepository.findDetalheById(chamadoId)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Chamado não encontrado."));
        Usuario autor = usuarioLogadoService.obterUsuarioLogado();

        validarPermissaoUpload(autor, chamado);

        if (chamado.getStatus().encerrado()) {
            throw new OperacaoNaoPermitidaException(
                "Não é possível anexar arquivos em um chamado com status %s.".formatted(chamado.getStatus()));
        }

        long quantidadeAtual = anexoRepository.countByChamadoId(chamadoId);
        if (quantidadeAtual >= ValidadorAnexo.MAX_ANEXOS_POR_CHAMADO) {
            throw new OperacaoNaoPermitidaException(
                "Limite máximo de %d anexos por chamado atingido.".formatted(ValidadorAnexo.MAX_ANEXOS_POR_CHAMADO));
        }

        String nomeLimpo = ValidadorAnexo.validarNomeOriginal(nomeOriginal);
        ValidadorAnexo.validarTamanho(conteudo);
        TipoAnexoPermitido tipo = ValidadorAnexo.detectarEValidarTipo(nomeLimpo, conteudo);
        String hashSha256 = ValidadorAnexo.calcularSha256(conteudo);
        String chaveStorage = ValidadorAnexo.gerarChaveStorage(chamadoId, tipo);

        anexoStoragePort.armazenar(chaveStorage, conteudo, tipo.getMimeType());
        try {
            Anexo anexo = new Anexo();
            anexo.setChamado(chamado);
            anexo.setNomeOriginal(nomeLimpo);
            anexo.setChaveStorage(chaveStorage);
            anexo.setMimeType(tipo.getMimeType());
            anexo.setTamanhoBytes(conteudo.length);
            anexo.setHashSha256(hashSha256);
            anexo.setEnviadoPor(autor);
            anexo.setCriadoEm(Instant.now());

            Anexo salvo = anexoRepository.saveAndFlush(anexo);
            return AnexoResponse.de(salvo);
        } catch (RuntimeException ex) {
            anexoStoragePort.remover(chaveStorage);
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public List<AnexoResponse> listarDoChamado(UUID chamadoId) {
        Chamado chamado = chamadoRepository.findDetalheById(chamadoId)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Chamado não encontrado."));
        Usuario usuario = usuarioLogadoService.obterUsuarioLogado();
        if (usuario.getPerfil() == PerfilUsuario.SOLICITANTE && !ehAutorDoChamado(usuario, chamado)) {
            throw new AccessDeniedException("Solicitante só pode consultar anexos dos próprios chamados.");
        }
        if (usuario.ehGestorUnidade() && (chamado.getUnidade() == null || !usuario.gerenciaUnidade(chamado.getUnidade().getId()))) {
            throw new AccessDeniedException("Gestor de unidade só pode consultar metadados de anexos da(s) sua(s) unidade(s).");
        }
        return anexoRepository.findByChamadoIdOrderByCriadoEmAsc(chamadoId).stream()
            .map(AnexoResponse::de)
            .toList();
    }

    /**
     * Recupera o conteúdo binário do anexo aplicando bloqueio estrito RN06 (403 para LIDERANCA_TI/GESTOR)
     * e grava na MESMA transação o evento imutável ANEXO_VISUALIZADO em eventos_historico (Métrica M12).
     */
    @Transactional
    public AnexoConteudo obterConteudoAuditado(UUID anexoId) {
        Anexo anexo = anexoRepository.findDetalheParaAuditoriaById(anexoId)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Anexo não encontrado."));
        Usuario visualizador = usuarioLogadoService.obterUsuarioLogado();

        validarPermissaoVisualizacaoRn06(visualizador, anexo.getChamado());

        byte[] conteudo = anexoStoragePort.recuperar(anexo.getChaveStorage());

        Map<String, Object> dadosEvento = new LinkedHashMap<>();
        dadosEvento.put("anexo_id", anexo.getId().toString());
        dadosEvento.put("nome_original", anexo.getNomeOriginal());
        dadosEvento.put("mime_type", anexo.getMimeType());
        dadosEvento.put("tamanho_bytes", anexo.getTamanhoBytes());
        dadosEvento.put("visualizado_por_id", visualizador.getId().toString());
        dadosEvento.put("visualizado_por_nome", visualizador.getNome());

        eventoHistoricoService.registrar(anexo.getChamado(), TipoEvento.ANEXO_VISUALIZADO, visualizador, dadosEvento);

        return new AnexoConteudo(
            anexo.getNomeOriginal(),
            anexo.getMimeType(),
            anexo.getTamanhoBytes(),
            conteudo
        );
    }

    private void validarPermissaoUpload(Usuario autor, Chamado chamado) {
        PerfilUsuario perfil = autor.getPerfil();
        if (perfil == PerfilUsuario.ANALISTA_SUPORTE || perfil == PerfilUsuario.ADMIN) {
            return;
        }
        if (perfil == PerfilUsuario.SOLICITANTE && ehAutorDoChamado(autor, chamado)) {
            return;
        }
        throw new AccessDeniedException("Apenas analistas de suporte ou o solicitante autor do chamado podem enviar anexos.");
    }

    private void validarPermissaoVisualizacaoRn06(Usuario visualizador, Chamado chamado) {
        PerfilUsuario perfil = visualizador.getPerfil();
        if (perfil == PerfilUsuario.ANALISTA_SUPORTE) {
            return;
        }
        if (perfil == PerfilUsuario.SOLICITANTE && ehAutorDoChamado(visualizador, chamado)) {
            return;
        }
        throw new AccessDeniedException(
            "Acesso negado (RN06): apenas analistas de suporte e o solicitante autor do chamado podem visualizar anexos.");
    }

    private boolean ehAutorDoChamado(Usuario usuario, Chamado chamado) {
        if (chamado.getCriadoPor() != null && usuario.getId().equals(chamado.getCriadoPor().getId())) {
            return true;
        }
        return chamado.getSolicitante() != null
            && chamado.getSolicitante().getUsuario() != null
            && usuario.getId().equals(chamado.getSolicitante().getUsuario().getId());
    }
}
