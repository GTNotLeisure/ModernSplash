package gkappa.modernsplash.reload;

public class ReloadFocus {

    private final boolean pauseOnLoss;
    private volatile boolean lost;

    public ReloadFocus(boolean pauseOnLoss) {
        this.pauseOnLoss = pauseOnLoss;
    }

    public void sample(boolean focused) {
        if (pauseOnLoss && !focused) lost = true;
    }

    public boolean lost() {
        return lost;
    }
}
