package com.shokiteufel.shokimod.dungeonkarte;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.shokiteufel.shokimod.data.ColourText;

import java.lang.reflect.Field;
import java.util.EnumMap;
import java.util.Map;

/**
 * All settings of the map at once, as they apply: either those of NoammAddons ({@link #ausNoamm}) or the Funny Map's
 * own ones ({@link #ausFeldern}). The display only asks here and does not know where a value comes from.
 */
public final class KartenEinstellungen {

    private final Map<KartenOption, Object> werte = new EnumMap<>(KartenOption.class);

    private KartenEinstellungen() {
    }

    /** Noamm's defaults, as they apply without any change */
    public static KartenEinstellungen standard() {
        KartenEinstellungen e = new KartenEinstellungen();
        for (KartenOption o : KartenOption.values()) {
            e.werte.put(o, o.vorgabe());
        }
        return e;
    }

    // ------------------------------------------------------------------ Access

    public boolean janein(KartenOption o) {
        return Boolean.TRUE.equals(werte.get(o));
    }

    public float komma(KartenOption o) {
        return ((Number) werte.get(o)).floatValue();
    }

    public int ganz(KartenOption o) {
        return ((Number) werte.get(o)).intValue();
    }

    /** A color as ARGB */
    public int farbe(KartenOption o) {
        return ((Number) werte.get(o)).intValue();
    }

    /** For tests: the value unchanged */
    public Object roh(KartenOption o) {
        return werte.get(o);
    }

    // ------------------------------------------------------------------ Comparing

    /** Are all values equal? Decimal numbers exact to three places (floating point residues do not count as a change) */
    public boolean gleich(KartenEinstellungen anderer) {
        if (anderer == null) return false;
        for (KartenOption o : KartenOption.values()) {
            Object a = werte.get(o);
            Object b = anderer.werte.get(o);
            if (a instanceof Number x && b instanceof Number y) {
                if (Math.abs(x.doubleValue() - y.doubleValue()) > 0.001) return false;
            } else if (!java.util.Objects.equals(a, b)) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ Writing into the own fields

    /**
     * Counterpart to {@link #ausFeldern}: writes the values into the fields of the Funny Map (switches, numbers, choices via their number, colors as
     * text of the color picker). What does not fit stays as it is.
     *
     * @return whether a field has changed
     */
    public boolean inFelder(Object felder) {
        if (felder == null) return false;
        boolean geaendert = false;
        for (KartenOption o : KartenOption.values()) {
            try {
                Field f = felder.getClass().getField(o.feld());
                Object alt = f.get(felder);
                Object neu = switch (o.art()) {
                    case JANEIN -> werte.get(o);
                    case KOMMA -> f.getType() == int.class ? (Object) Math.round(komma(o)) : (Object) komma(o);
                    case GANZ -> {
                        if (f.getType().isEnum()) {
                            Object[] konstanten = f.getType().getEnumConstants();
                            int i = Math.max(0, Math.min(konstanten.length - 1, ganz(o)));
                            yield konstanten[i];
                        }
                        yield (Object) ganz(o);
                    }
                    case FARBE -> {
                        // The picker's text stays if it names the same color (it also carries speed and notation)
                        String text = alt instanceof String s ? s : null;
                        yield text != null && ColourText.argb(text, ~farbe(o)) == farbe(o) ? text : ColourText.ofArgb(farbe(o));
                    }
                };
                if (!java.util.Objects.equals(alt, neu)) {
                    if (alt instanceof Number x && neu instanceof Number y && Math.abs(x.doubleValue() - y.doubleValue()) <= 0.001) continue;
                    f.set(felder, neu);
                    geaendert = true;
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // no field or not writable: stays
            }
        }
        return geaendert;
    }

    /** A copy with one changed value - for tests and the sync */
    public KartenEinstellungen mit(KartenOption o, Object wert) {
        KartenEinstellungen e = new KartenEinstellungen();
        e.werte.putAll(werte);
        e.werte.put(o, o.begrenzt(wert));
        return e;
    }

    /** The value of a setting the way Noamm stores it (switch, number, ARGB as integer) */
    public Object fuerNoamm(KartenOption o) {
        return werte.get(o);
    }

    // ------------------------------------------------------------------ Source 1: Noamm's config

    /**
     * The settings from the {@code configSettings} part of its config. What is missing there (it writes everything, but an old file does not know newer
     * settings) stays at its default value; the same goes for what cannot be read.
     */
    public static KartenEinstellungen ausNoamm(JsonObject configSettings) {
        KartenEinstellungen e = standard();
        if (configSettings == null) {
            return e;
        }
        for (KartenOption o : KartenOption.values()) {
            JsonElement j = configSettings.get(o.jsonName());
            if (j == null || !j.isJsonPrimitive()) {
                continue;
            }
            try {
                Object wert = switch (o.art()) {
                    case JANEIN -> j.getAsJsonPrimitive().isBoolean() ? (Object) j.getAsBoolean() : null;
                    case KOMMA -> (Object) j.getAsFloat();
                    case GANZ -> (Object) (int) Math.round(j.getAsDouble());
                    // Its colors are stored as Color.getRGB(), that is, ARGB as a signed integer
                    case FARBE -> (Object) (int) j.getAsLong();
                };
                if (wert != null) {
                    e.werte.put(o, o.begrenzt(wert));
                }
            } catch (RuntimeException ignored) {
                // not readable: the default value stays
            }
        }
        return e;
    }

    // ------------------------------------------------------------------ Source 2: the Funny Map's own settings

    /**
     * The settings from the fields of the Funny Map. For every {@link KartenOption} there is a field there under the name {@link KartenOption#feld()}:
     * a switch, a number, a choice (its number) or a color as text of the color picker.
     */
    public static KartenEinstellungen ausFeldern(Object felder) {
        KartenEinstellungen e = standard();
        if (felder == null) {
            return e;
        }
        for (KartenOption o : KartenOption.values()) {
            try {
                Field f = felder.getClass().getField(o.feld());
                Object v = f.get(felder);
                if (v == null) {
                    continue;
                }
                Object wert = switch (o.art()) {
                    case JANEIN -> v instanceof Boolean ? v : null;
                    case KOMMA -> v instanceof Number n ? (Object) n.floatValue() : null;
                    case GANZ -> v instanceof Number n ? (Object) n.intValue() : v instanceof Enum<?> en ? (Object) en.ordinal() : null;
                    case FARBE -> v instanceof String s ? (Object) ColourText.argb(s, ((Number) o.vorgabe()).intValue()) : null;
                };
                if (wert != null) {
                    e.werte.put(o, o.begrenzt(wert));
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // no field or not readable: the default value stays (the test ensures that there is a field for every setting)
            }
        }
        return e;
    }
}
