package cn.miststar.weather;

/** An entity with a local weather field. Return null for dormant individuals. */
public interface WeatherSource {
    WeatherKind weatherKind();
    default float weatherStrength() { return 1; }
}
