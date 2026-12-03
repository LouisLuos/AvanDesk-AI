package com.avandesk.api.chamado.repository;

import com.avandesk.api.chamado.entity.Chamado;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChamadoSpecificationTest {

    @Mock private Root<Chamado> root;
    @Mock private CriteriaQuery<?> query;
    @Mock private CriteriaBuilder cb;
    @Mock private Path<Object> codigoPath;
    @Mock private Expression<String> codigoUpper;
    @Mock private Predicate predicateEsperado;

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void deveAplicarBuscaParcialCaseInsensitivePorCodigo() {
        when(root.get("codigo")).thenReturn(codigoPath);
        when(cb.upper((Expression) codigoPath)).thenReturn(codigoUpper);
        when(cb.like(codigoUpper, "%000127%", '\\')).thenReturn(predicateEsperado);

        Predicate resultado = ChamadoSpecification.comCodigo("  000127 ").toPredicate(root, query, cb);

        assertSame(predicateEsperado, resultado);
        verify(cb).like(codigoUpper, "%000127%", '\\');
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void deveEscaparCuringasSqlNaBuscaPorCodigo() {
        when(root.get("codigo")).thenReturn(codigoPath);
        when(cb.upper((Expression) codigoPath)).thenReturn(codigoUpper);
        when(cb.like(codigoUpper, "%LUM\\%\\_\\\\2026%", '\\')).thenReturn(predicateEsperado);

        Predicate resultado = ChamadoSpecification.comCodigo("lum%_\\2026").toPredicate(root, query, cb);

        assertSame(predicateEsperado, resultado);
        verify(cb).like(codigoUpper, "%LUM\\%\\_\\\\2026%", '\\');
    }
}
