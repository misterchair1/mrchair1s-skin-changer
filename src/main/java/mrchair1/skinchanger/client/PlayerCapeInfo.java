package mrchair1.skinchanger.client;

public record PlayerCapeInfo(String name, int width, int height, String error) {
    public boolean isValid() {
        return error == null;
    }
}
