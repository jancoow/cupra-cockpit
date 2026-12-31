package moi3.dashboard;

/**
 * One set of colours, by what they mean. Pages read Theme.now while drawing and keep no colour, so another theme shows with the next frame.
 * Every theme goes with every Look. HMI thread.
 */
final class Theme {
    /** The key is what is stored, so it never changes. */
    final String key,name;
    /** Surfaces: page, side panels and lists, sunken places, buttons, buttons that cannot be used or are not chosen, lines between rows. */
    int background,panel,well,button,flat,divider;
    /** Text: normal, secondary, and for what cannot be used now. */
    int text,muted,dim;
    /** What is chosen or active: surfaces, lines and symbols, the same as text, and text on a surface of the accent. */
    int accent,accentText,onAccent;
    /** Ordinary readings without a meaning of their own: engine speed, temperatures, G-force, most graphs. */
    int gauge;
    /** The unlit part of a bar, and its unlit last parts. */
    int track,cautionTrack,warningTrack;
    /** Meanings, the same everywhere: driving on electricity, on petrol, energy that comes back, too much, asked but not confirmed. */
    int electric,petrol,recovery,warning,pending;
    /** Graph of an electric reading. */
    int electricGraph;
    /** Lines of the G-force circle, zero line of a graph, seat heating that is off. */
    int ring,grid,axis,seatOff;
    /** Line of the frame and the faint one inside it. */
    int line,innerLine;

    /** The air of the climate: warm or cold. */
    int heating(){return petrol;}
    int cooling(){return electric;}

    /** The accent hardly differs from text, so a chosen button is filled with it instead of underlined. */
    boolean filled;

    private Theme(String key,String name){this.key=key;this.name=name;}

    /** The first is the default. */
    static final Theme[] ALL={copper(),calm(),classic(),red(),day(),night(),graphite()};
    static Theme now=ALL[0];

    private static Theme copper() {
        Theme t=new Theme("copper","Copper");
        t.background=0xFF0A0B0F;t.panel=0xFF14151C;t.well=0xFF101116;t.button=0xFF2B2D37;t.flat=0xFF1B1C24;t.divider=0xFF33343E;
        t.text=0xFFF3EEEA;t.muted=0xFF9A9AA3;t.dim=0xFF55565F;
        t.accent=t.accentText=t.gauge=t.petrol=t.line=t.electricGraph=0xFFE39A6B;t.onAccent=t.background;t.innerLine=0x50E39A6B;
        t.electric=0xFF5FC3D0;t.recovery=0xFF7FDB95;t.warning=0xFFFF4A3D;t.pending=0xFFF5C24C;
        t.track=0xFF26272F;t.cautionTrack=0xFF4A3F22;t.warningTrack=0xFF55211E;
        t.ring=0xFF5A5B64;t.grid=0xFF44454E;t.axis=0xFF4A4B55;t.seatOff=0xFF08090C;
        return t;
    }
    /** Soft slate and sand. */
    private static Theme calm() {
        Theme t=new Theme("calm","Calm");
        t.background=0xFF171B21;t.panel=0xFF1F242B;t.well=0xFF1A1E24;t.button=0xFF2C333C;t.flat=0xFF242A32;t.divider=0xFF323943;
        t.text=0xFFE6E8EA;t.muted=0xFF98A1AC;t.dim=0xFF56606B;
        t.accent=t.accentText=0xFFE6D3AE;t.gauge=0xFFD5D9DE;t.onAccent=t.background;t.line=0xFF8A7F6B;t.innerLine=0x508A7F6B;
        t.electric=t.electricGraph=0xFF6CB6EA;t.petrol=0xFFE0925C;t.recovery=0xFF86C99A;t.warning=0xFFE8695E;t.pending=0xFFF2C230;
        t.track=0xFF2A3038;t.cautionTrack=0xFF453E2A;t.warningTrack=0xFF4A2D2D;
        t.ring=0xFF3E4650;t.grid=0xFF2F363F;t.axis=0xFF4A535E;t.seatOff=0xFF14171C;
        return t;
    }
    /** Dark green and brass. */
    private static Theme classic() {
        Theme t=new Theme("classic","Classic");
        t.background=0xFF0A1411;t.panel=0xFF11201B;t.well=0xFF0C1714;t.button=0xFF20342D;t.flat=0xFF172822;t.divider=0xFF2A4038;
        t.text=0xFFF4EDDC;t.muted=0xFF9FAEA2;t.dim=0xFF566A60;
        t.accent=t.accentText=0xFFD9B877;t.gauge=0xFFE9DDC0;t.onAccent=t.background;t.line=0xFFA08A58;t.innerLine=0x50A08A58;
        t.electric=t.electricGraph=0xFF74BDEB;t.petrol=0xFFF28C4B;t.recovery=0xFF86D67C;t.warning=0xFFFF5545;t.pending=0xFFFFE34D;
        t.track=0xFF243A32;t.cautionTrack=0xFF4B4726;t.warningTrack=0xFF5C2A22;
        t.ring=0xFF5D7368;t.grid=0xFF3A5147;t.axis=0xFF4F665B;t.seatOff=0xFF0A1411;
        return t;
    }
    /** Red on black. Readings are white, so red stays free for the warnings and the controls. */
    private static Theme red() {
        Theme t=new Theme("red","Red");
        t.background=0xFF050506;t.panel=0xFF121214;t.well=0xFF0B0B0C;t.button=0xFF29292D;t.flat=0xFF1A1A1D;t.divider=0xFF333338;
        t.text=0xFFFFFFFF;t.muted=0xFFA3A3AA;t.dim=0xFF5A5A62;
        t.accent=0xFFE3242B;t.accentText=t.text;t.gauge=0xFFF2F2F4;t.onAccent=0xFFFFFFFF;t.line=t.accent;t.innerLine=0x50E3242B;
        t.electric=t.electricGraph=0xFF4DB8FF;t.petrol=0xFFFF9A3D;t.recovery=0xFF4FE08A;t.warning=0xFFFF4B4B;t.pending=0xFFFFD83D;
        t.track=0xFF27272B;t.cautionTrack=0xFF4A4120;t.warningTrack=0xFF571D1F;
        t.ring=0xFF5A5A60;t.grid=0xFF404046;t.axis=0xFF4C4C54;t.seatOff=0xFF050506;
        t.filled=true;
        return t;
    }
    /** Light, for a bright day. */
    private static Theme day() {
        Theme t=new Theme("day","Day");
        t.background=0xFFE6E9ED;t.panel=0xFFF8F9FB;t.well=0xFFECEEF2;t.button=0xFFD6DBE2;t.flat=0xFFE1E5EA;t.divider=0xFFCDD3DA;
        t.text=0xFF12161C;t.muted=0xFF505965;t.dim=0xFF9AA3AE;
        t.accent=t.accentText=0xFF1D3557;t.gauge=0xFF3D4C5F;t.onAccent=0xFFFFFFFF;t.line=0xFF7C8CA3;t.innerLine=0x507C8CA3;
        t.electric=t.electricGraph=0xFF0062B8;t.petrol=0xFFA84300;t.recovery=0xFF0F7038;t.warning=0xFFCC1A1A;t.pending=0xFF7D5800;
        t.track=0xFFCBD1D9;t.cautionTrack=0xFFDCCB9C;t.warningTrack=0xFFE6B4B0;
        t.ring=0xFF9AA4B0;t.grid=0xFFC3CAD3;t.axis=0xFF8D97A3;t.seatOff=0xFFB4BCC7;
        t.filled=true;
        return t;
    }
    /** Little light in a dark car: black and grey, and colour only where it means something. */
    private static Theme night() {
        Theme t=new Theme("night","Night");
        t.background=0xFF000000;t.panel=0xFF101010;t.well=0xFF080808;t.button=0xFF262626;t.flat=0xFF191919;t.divider=0xFF333333;
        t.text=0xFFFFFFFF;t.muted=0xFFB4B4B4;t.dim=0xFF6A6A6A;
        t.accent=0xFFC6C6C6;t.accentText=t.text;t.gauge=0xFFD8D8D8;t.onAccent=t.background;t.line=0xFF767676;t.innerLine=0x50767676;
        t.electric=t.electricGraph=0xFF4CC2FF;t.petrol=0xFFFF8A2B;t.recovery=0xFF44E07A;t.warning=0xFFFF4040;t.pending=0xFFFFE100;
        t.track=0xFF2B2B2B;t.cautionTrack=0xFF4D4400;t.warningTrack=0xFF5A1717;
        t.ring=0xFF5A5A5A;t.grid=0xFF3A3A3A;t.axis=0xFF5A5A5A;t.seatOff=0xFF484848;
        t.filled=true;
        return t;
    }
    /** Neutral grey and white. */
    private static Theme graphite() {
        Theme t=new Theme("graphite","Graphite");
        t.background=0xFF111214;t.panel=t.well=0xFF1C1D20;t.button=0xFF2D2F34;t.flat=0xFF232529;t.divider=0xFF2D2F34;
        t.text=0xFFF5F6F7;t.muted=0xFFA0A4AB;t.dim=0xFF62666E;
        t.accent=0xFFECEEF1;t.accentText=t.text;t.gauge=0xFFD9DCE1;t.onAccent=t.background;t.line=0xFF7A808A;t.innerLine=0x507A808A;
        t.electric=t.electricGraph=0xFF58B4F5;t.petrol=0xFFF5964F;t.recovery=0xFF5FD48C;t.warning=0xFFFF5A52;t.pending=0xFFFFD84A;
        t.track=0xFF313439;t.cautionTrack=0xFF4A4226;t.warningTrack=0xFF58292A;
        t.ring=0xFF3C3F46;t.grid=0xFF2D2F34;t.axis=0xFF4C5058;t.seatOff=0xFF45484F;
        t.filled=true;
        return t;
    }
}
