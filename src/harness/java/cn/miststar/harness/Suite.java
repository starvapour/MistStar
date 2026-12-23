package cn.miststar.harness;

/** A named group of connection cases that shares servers and clients. Cases run in the order of the code. */
public interface Suite {
    String name();

    void run(Stage stage);
}
