package com.poweredlights.client;

/** How the drawn beam is laid over what is behind it. Named in the client config; no client code here. */
public enum BeamBlend {
    /**
     * A haze: what is behind the beam is moved towards the beam's colour, so the beam shows against
     * the dark and leaves what is already bright almost as it was.
     */
    HAZE,
    /**
     * The beam's colour, at the strength of its opacity, wherever what is behind it is darker; what
     * is brighter is left exactly as it was.
     */
    LIGHTEN,
    /** The beam's light added on top, which brightens everything behind it. */
    GLOW
}
