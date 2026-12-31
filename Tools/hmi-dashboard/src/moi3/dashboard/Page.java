package moi3.dashboard;

/** One full-screen page. draw() runs on every frame, so it must not read files or call the car. */
interface Page {
    void draw(Painter painter,Readings readings);
    /** Handles a tap that is not on the shared navigation bar (the bottom 70 pixels). Returns true if the page used it. */
    boolean tap(float x,float y);
}
