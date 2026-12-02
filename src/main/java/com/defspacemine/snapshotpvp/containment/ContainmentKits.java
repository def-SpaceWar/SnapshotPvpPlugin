package com.defspacemine.snapshotpvp.containment;

import java.util.List;

public final class ContainmentKits {

    private static final String SOURCE_WORLD = "template_containment";
    private static final List<ContainmentKit> KITS = List.of(
        new ContainmentKit(
            "combatant",
            "Combatant",
            "Well trained at the sword.",
            SOURCE_WORLD,
            -4,
            101,
            2
        ),
        new ContainmentKit(
            "bruiser",
            "Bruiser",
            "Chop people up quickly.",
            SOURCE_WORLD,
            -4,
            101,
            1
        ),
        new ContainmentKit(
            "athlete",
            "Athlete",
            "Tridents are fun to throw and poke with.",
            SOURCE_WORLD,
            -4,
            101,
            0
        ),
        new ContainmentKit(
            "player",
            "Player",
            "( ͡° ͜ʖ ͡°)",
            SOURCE_WORLD,
            -4,
            101,
            -1
        ),
        new ContainmentKit(
            "safety-first",
            "Safety First",
            "Always following safety regulations.",
            SOURCE_WORLD,
            -4,
            101,
            -2
        )
    );

    private ContainmentKits() {}

    public static List<ContainmentKit> all() {
        return KITS;
    }
}
