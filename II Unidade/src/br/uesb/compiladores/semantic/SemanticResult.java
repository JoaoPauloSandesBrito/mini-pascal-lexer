package br.uesb.compiladores.semantic;

import br.uesb.compiladores.parser.Diagnostic;

import java.util.List;
import java.util.Map;

public record SemanticResult(Map<String, Symbol> symbols, List<Diagnostic> diagnostics) { }

