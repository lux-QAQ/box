# SnakeYAML uses reflection for JavaBeans, Iris only passes maps and scalars.
-dontwarn java.beans.**
-keep class org.yaml.snakeyaml.** { *; }
