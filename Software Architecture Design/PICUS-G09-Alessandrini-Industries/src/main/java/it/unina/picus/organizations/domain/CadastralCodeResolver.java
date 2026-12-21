package it.unina.picus.organizations.domain;

import java.util.Optional;

public interface CadastralCodeResolver {
    Optional<String> resolveBelfioreCode(String placeOrCode);
}
