package gkappa.modernsplash.reload;

public interface ReloadDisplay extends AutoCloseable {

    boolean isAvailable();

    float displayed();

    @Override
    void close();
}
