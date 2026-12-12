package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.ports.RolePinRepository;

/** A role version a card is worked under (card://JAVA-405): {@code cards.get}'s {@code rolePins}. */
public record RolePinView(String phase, String roleId, int version, String source) {

    static RolePinView of(RolePinRepository.Pin pin) {
        return new RolePinView(pin.phase().wire(), pin.roleId(), pin.version(), pin.source());
    }
}
