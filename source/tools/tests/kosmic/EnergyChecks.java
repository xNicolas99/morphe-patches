package org.ungoogled.samsungkeyboard;

import org.ungoogled.honeyboardexport.KosmicPalette;

public class EnergyChecks {
    public static void main(String[] args) {
        assert !KosmicEnergy.supported(Integer.MIN_VALUE, 60);
        assert !KosmicEnergy.supported(0, 60);
        assert !KosmicEnergy.supported(3000000, 12);
        assert !KosmicEnergy.supported(3000000, 105);
        KosmicEnergy stats = new KosmicEnergy();
        for (boolean first : new boolean[]{true,false}) {
            double diff = KosmicEnergy.difference(4000000, first ? 3990000 : 3989000,
                    3979000,80,120000,120000,first);
            assert Math.abs(diff-.6) < 1E-8;
            stats.add(diff);
            for (int bad : new int[]{Integer.MIN_VALUE, 0, 4000000, 3980000, 4100000}) {
                double reject = KosmicEnergy.difference(4000000,3990000,bad,80,120000,119999,first);
                assert Double.isNaN(reject);
                stats.add(reject);
            }
            assert Double.isFinite(KosmicEnergy.difference(4000000,3990000,3980000,80,120000,120000,first));
            for (int bad : new int[]{Integer.MIN_VALUE, 0, 3990000, 4000000, 4100000}) {
                double reject = KosmicEnergy.difference(4000000,3990000,bad,80,120000,120000,first);
                assert Double.isNaN(reject);
                stats.add(reject);
            }
            assert Double.isNaN(KosmicEnergy.difference(4000000,4000000,3980000,80,120000,120000,first));
            assert Double.isNaN(KosmicEnergy.difference(4000000,3990000,4000000,80,120000,120000,first));
            assert Double.isNaN(KosmicEnergy.difference(4000000,3990000,3980000,80,120000,130000,first));
        }
        assert stats.count==2 && Math.abs(stats.mean-.6)<1E-8 && stats.spread()==0;
        stats.add(-.6);
        assert stats.spread() > stats.mean;
        KosmicProfile profile = new KosmicProfile(1);
        profile.feedback = KosmicProfile.NONE;
        assert profile.hasMotion();
        profile.strength = 0;
        assert !profile.hasMotion();
        profile.strength = 75;
        profile.scene = 0;
        assert !profile.hasMotion();
        profile.scene = 2;
        profile.idle = 0;
        assert !profile.hasMotion();
        profile.buddy = 1;
        assert profile.hasMotion();
        profile.buddy = 0;
        profile.feedback = KosmicProfile.LIGHT;
        assert profile.hasMotion();
        for (int d=1;d<=10;d++) {
            KosmicProfile p = new KosmicProfile(d);
            for (int effect=0;effect<=7;effect++) {
                p.feedback=effect;
                p.color(0x020304);
                assert new KosmicPalette(p.palette().encoded()).design==d;
                assert p.copy().pack().equals(p.pack());
                assert KosmicProfile.unpack("999:a:b:",p)==p;
            }
        }
        System.out.println("Kosmic discharge ordering, invalid samples, variance and profile round-trips passed.");
    }
}
