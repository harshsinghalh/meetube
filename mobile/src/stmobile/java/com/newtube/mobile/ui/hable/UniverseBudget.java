package com.newtube.mobile.ui.hable;

/** Let the GL worker reduce star overdraw only when it is actually losing
 * submitted poses. EGL swap duration alone includes normal vsync waiting.
 * Keep scene timing and colors independent of this rendering decision. */
final class UniverseBudget {
    private int delivered, superseded, clean;
    private float target=1f, density=1f;

    float next(boolean skipped){
        if(skipped)superseded++;
        if(++delivered==24){
            if(superseded>=4){
                target=Math.max(.48f,target-.13f);
                clean=0;
            } else if(superseded==0){
                if(++clean==5){
                    target=Math.min(1f,target+.065f);
                    clean=0;
                }
            } else clean=0;
            delivered=0;
            superseded=0;
        }
        // Ease the density of the same deterministic star prefix. No heap or
        // buffer allocations, texture changes or jumps in apparent brightness.
        density+=Math.max(-.008f,Math.min(.008f,target-density));
        return density;
    }
}
