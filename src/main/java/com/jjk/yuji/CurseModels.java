package com.jjk.yuji;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

import java.util.ArrayList;
import java.util.List;

/**
 * 31 hand-built curse bodies: 6 per grade (Grade 4 ... Special Grade) + the Finger Bearer (index 30).
 * Every one has its own silhouette: flies, rats, worms, frogs, birds, knights, hounds, serpents, eyeball masses...
 * Ground is at y = 24 in model space. Parts carry a "kind" that tells the animator how to move them.
 */
public class CurseModels {
    public static final int COUNT = 31;
    public static final int BEARER = 30;

    // part kinds
    public static final int ARM_R = 0, ARM_L = 1, LEG_A = 2, LEG_B = 3, SWAY = 4, FLAP = 5, SPIN = 6, HEAD = 7, STATIC = 8, TAIL = 9, SEG = 10;

    public static class Rec {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        public final List<String> names = new ArrayList<>();
        public final List<Integer> kinds = new ArrayList<>();
        public final List<float[]> base = new ArrayList<>();
        public float h = 32f, w = 16f;
        public boolean hover = false;
        public float[] tint = {1f, 1f, 1f};
        int n = 0;

        Rec size(float h, float w) { this.h = h; this.w = w; return this; }
        Rec hover() { this.hover = true; return this; }
        Rec tint(float r, float g, float b) { tint = new float[]{r, g, b}; return this; }

        Rec pr(int kind, int u, int v, float x, float y, float z, float bw, float bh, float bd,
               float px, float py, float pz, float rx, float ry, float rz) {
            String name = "p" + (n++);
            root.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, bw, bh, bd),
                    PartPose.offsetAndRotation(px, py, pz, rx, ry, rz));
            names.add(name); kinds.add(kind); base.add(new float[]{px, py, pz, rx, ry, rz});
            return this;
        }

        Rec p(int kind, int u, int v, float x, float y, float z, float bw, float bh, float bd, float px, float py, float pz) {
            return pr(kind, u, v, x, y, z, bw, bh, bd, px, py, pz, 0f, 0f, 0f);
        }

        /** glowing eye: s x s, sits on the front (-z) side relative to the pivot */
        Rec eye(int kind, float x, float y, float z, int s, float px, float py, float pz) {
            return p(kind, 58, 58, x, y, z, s, s, 1, px, py, pz);
        }

        /** toothy mouth, w <= 8, hh <= 4 */
        Rec mouth(int kind, float x, float y, float z, int mw, int mh, float px, float py, float pz) {
            return p(kind, 47, 57, x, y, z, mw, mh, 1, px, py, pz);
        }

        Rec spike(int kind, float px, float py, float pz, float len, float t, float rx, float ry, float rz) {
            return pr(kind, 24, 32, -t / 2f, -len, -t / 2f, t, len, t, px, py, pz, rx, ry, rz);
        }

        Rec tentacles(int n, float radius, float y, float len, float t, int u, int v) {
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n;
                float cx = (float) Math.cos(a), sz = (float) Math.sin(a);
                pr(SWAY, u, v, -t / 2f, 0, -t / 2f, t, len, t, cx * radius, y, sz * radius, sz * 0.4f, 0f, -cx * 0.4f);
            }
            return this;
        }
    }

    static final Rec[] CACHE = new Rec[COUNT];

    public static Rec rec(int i) {
        if (CACHE[i] == null) CACHE[i] = build(i);
        return CACHE[i];
    }

    public static LayerDefinition def(int i) { return LayerDefinition.create(rec(i).mesh, 64, 64); }

    public static int index(int grade, int variant) {
        if (variant == 6) return BEARER;
        return Math.max(0, Math.min(4, grade)) * 6 + Math.max(0, Math.min(5, variant));
    }

    // helpers for common limbs
    static void legsPair(Rec r, float py, float len, float spread, float t, int u, int v) {
        r.p(LEG_A, u, v, -t / 2f, 0, -t / 2f, t, len, t, -spread, py, 0);
        r.p(LEG_B, u, v, -t / 2f, 0, -t / 2f, t, len, t, spread, py, 0);
    }

    static void arms(Rec r, float px, float py, float len, float t, int u, int v) {
        r.p(ARM_R, u, v, -t / 2f, -1, -t / 2f, t, len, t, -px, py, 0);
        r.p(ARM_L, u, v, -t / 2f, -1, -t / 2f, t, len, t, px, py, 0);
    }

    static Rec build(int i) {
        Rec r = new Rec();
        switch (i) {
            // ================================================= GRADE 4
            case 0 -> { // Wraith: tattered floating cloak with one huge eye
                r.size(34, 14).hover().tint(0.9f, 0.9f, 1.1f);
                r.p(STATIC, 16, 16, -6, -6, -4, 12, 6, 8, 0, 24, 0);
                r.p(SWAY, 16, 16, -5, -12, -3, 10, 6, 6, 0, 24, 0);
                r.p(STATIC, 16, 16, -4, -18, -3, 8, 6, 6, 0, 24, 0);
                r.p(HEAD, 0, 0, -4, -8, -4, 8, 8, 8, 0, 6, 0);
                r.eye(HEAD, -2, -6, -4.8f, 4, 0, 6, 0);
                arms(r, 6, 10, 14, 2, 40, 16);
                r.tentacles(5, 3, 22, 7, 2, 0, 32);
            }
            case 1 -> { // Crawler: six-legged spider with a human-ish face
                r.size(15, 20).tint(1.0f, 0.9f, 0.9f);
                r.p(STATIC, 0, 0, -5, -4, -6, 10, 7, 12, 0, 16, 0);
                r.p(HEAD, 32, 0, -3, -3, -6, 6, 6, 6, 0, 15, -6);
                r.eye(HEAD, -2.5f, -2, -6.9f, 2, 0, 15, -6); r.eye(HEAD, 0.5f, -2, -6.9f, 2, 0, 15, -6);
                r.mouth(HEAD, -2, 1, -6.9f, 4, 2, 0, 15, -6);
                for (int k = 0; k < 3; k++) {
                    float z = -4 + k * 4;
                    r.pr((k % 2 == 0) ? LEG_A : LEG_B, 0, 40, -1, 0, -1, 2, 8, 2, -5, 17, z, 0, 0, 0.7f);
                    r.pr((k % 2 == 0) ? LEG_B : LEG_A, 0, 40, -1, 0, -1, 2, 8, 2, 5, 17, z, 0, 0, -0.7f);
                }
                r.spike(STATIC, 0, 12, 2, 4, 2, 0.2f, 0, 0);
            }
            case 2 -> { // Gnat: bloated fly with four wings and a stinger
                r.size(14, 20).hover().tint(1.0f, 1.0f, 0.8f);
                r.p(STATIC, 0, 0, -3, -3, -4, 6, 6, 8, 0, 16, 0);
                r.p(HEAD, 32, 0, -3, -3, -3, 6, 6, 5, 0, 16, -5);
                r.eye(HEAD, -3, -2, -3.9f, 3, 0, 16, -5); r.eye(HEAD, 0, -2, -3.9f, 3, 0, 16, -5);
                r.p(FLAP, 40, 16, -9, -0.5f, -3, 9, 1, 6, -2, 13, 0);
                r.p(FLAP, 40, 16, 0, -0.5f, -3, 9, 1, 6, 2, 13, 0);
                r.p(FLAP, 40, 16, -7, -0.5f, 0, 7, 1, 5, -2, 14, 1);
                r.p(FLAP, 40, 16, 0, -0.5f, 0, 7, 1, 5, 2, 14, 1);
                r.p(STATIC, 24, 40, -0.5f, -0.5f, 0, 1, 1, 6, 0, 17, 4);
                r.p(LEG_A, 0, 40, -0.5f, 0, -0.5f, 1, 4, 1, -2, 19, -2); r.p(LEG_B, 0, 40, -0.5f, 0, -0.5f, 1, 4, 1, 2, 19, -2);
                r.p(LEG_B, 0, 40, -0.5f, 0, -0.5f, 1, 4, 1, -2, 19, 2); r.p(LEG_A, 0, 40, -0.5f, 0, -0.5f, 1, 4, 1, 2, 19, 2);
            }
            case 3 -> { // Rat: long-tailed rodent with huge teeth
                r.size(12, 14).tint(0.85f, 0.8f, 0.8f);
                r.p(STATIC, 0, 0, -3, -3, -6, 6, 6, 10, 0, 19, 0);
                r.p(HEAD, 32, 0, -2.5f, -2.5f, -5, 5, 5, 5, 0, 18, -6);
                r.eye(HEAD, -2, -2, -5.9f, 1, 0, 18, -6); r.eye(HEAD, 1, -2, -5.9f, 1, 0, 18, -6);
                r.mouth(HEAD, -2, 0.5f, -5.9f, 4, 2, 0, 18, -6);
                r.p(HEAD, 0, 32, -3.5f, -4.5f, -1, 2, 3, 1, 0, 18, -6); r.p(HEAD, 0, 32, 1.5f, -4.5f, -1, 2, 3, 1, 0, 18, -6);
                r.p(LEG_A, 0, 40, -1, 0, -1, 2, 3, 2, -2.5f, 21, -3.5f); r.p(LEG_B, 0, 40, -1, 0, -1, 2, 3, 2, 2.5f, 21, -3.5f);
                r.p(LEG_B, 0, 40, -1, 0, -1, 2, 3, 2, -2.5f, 21, 3.5f); r.p(LEG_A, 0, 40, -1, 0, -1, 2, 3, 2, 2.5f, 21, 3.5f);
                r.p(TAIL, 0, 22, -0.5f, -0.5f, 0, 1, 1, 13, 0, 19, 5);
            }
            case 4 -> { // Mite: segmented larva with a gaping mouth
                r.size(13, 12).tint(1.0f, 0.85f, 0.7f);
                r.p(SEG, 0, 0, -2.5f, -5, -2.5f, 5, 5, 5, 0, 24, 9);
                r.p(SEG, 0, 0, -3, -6, -2.5f, 6, 6, 5, 0, 24, 5);
                r.p(SEG, 0, 0, -3.5f, -7, -2.5f, 7, 7, 5, 0, 24, 1);
                r.p(HEAD, 32, 0, -4, -8, -4, 8, 8, 8, 0, 24, -4);
                r.eye(HEAD, -3, -6, -4.9f, 2, 0, 24, -4); r.eye(HEAD, 1, -6, -4.9f, 2, 0, 24, -4);
                r.mouth(HEAD, -4, -3, -4.9f, 8, 3, 0, 24, -4);
                r.spike(SEG, 0, 18, 1, 4, 2, 0, 0, 0); r.spike(SEG, 0, 18, 5, 3, 2, 0, 0, 0);
            }
            case 5 -> { // Dust Spirit: round soot blob with tiny arms and many eyes
                r.size(15, 14).tint(0.7f, 0.7f, 0.75f);
                r.p(STATIC, 0, 0, -5, -10, -5, 10, 10, 10, 0, 24, 0);
                r.eye(STATIC, -4, -8, -5.9f, 3, 0, 24, 0); r.eye(STATIC, 1, -7, -5.9f, 3, 0, 24, 0);
                r.eye(STATIC, -1, -4, -5.9f, 2, 0, 24, 0); r.eye(STATIC, 3, -3, -5.9f, 2, 0, 24, 0);
                r.mouth(STATIC, -3, -2, -5.9f, 5, 2, 0, 24, 0);
                r.tentacles(8, 5, 18, 5, 2, 16, 32);
                arms(r, 6, 17, 6, 2, 40, 16);
            }
            // ================================================= GRADE 3
            case 6 -> { // Rattle: skeletal humanoid with a long reach
                r.size(34, 14).tint(1.1f, 1.1f, 1.0f);
                r.p(HEAD, 0, 0, -4, -8, -4, 8, 8, 8, 0, 0, 0);
                r.eye(HEAD, -3, -6, -4.9f, 2, 0, 0, 0); r.eye(HEAD, 1, -6, -4.9f, 2, 0, 0, 0);
                r.mouth(HEAD, -3, -2, -4.9f, 6, 2, 0, 0, 0);
                r.p(STATIC, 16, 16, -1, 0, -1, 2, 12, 2, 0, 0, 0);
                for (int k = 0; k < 3; k++) r.p(STATIC, 24, 32, -5, 2 + k * 3, -2.5f, 10, 1, 1, 0, 0, 0);
                arms(r, 5, 2, 18, 2, 40, 16);
                legsPair(r, 12, 12, 2, 2, 0, 16);
            }
            case 7 -> { // Blade: humanoid with forearm blades and back spines
                r.size(34, 18).tint(1.0f, 0.8f, 0.8f);
                r.p(HEAD, 0, 0, -4, -8, -4, 8, 8, 8, 0, 0, 0);
                r.eye(HEAD, -3, -5, -4.9f, 2, 0, 0, 0); r.eye(HEAD, 1, -5, -4.9f, 2, 0, 0, 0);
                r.spike(HEAD, 0, -8, 0, 6, 2, 0, 0, 0);
                r.p(STATIC, 16, 16, -4, 0, -2, 8, 12, 4, 0, 0, 0);
                r.p(ARM_R, 40, 16, -1.5f, -1, -1.5f, 3, 9, 3, -5.5f, 2, 0);
                r.p(ARM_R, 24, 40, -0.5f, 7, -3, 1, 15, 4, -5.5f, 2, 0);
                r.p(ARM_L, 40, 16, -1.5f, -1, -1.5f, 3, 9, 3, 5.5f, 2, 0);
                r.p(ARM_L, 24, 40, -0.5f, 7, -3, 1, 15, 4, 5.5f, 2, 0);
                legsPair(r, 12, 12, 2, 4, 0, 16);
                for (int k = -1; k <= 1; k++) r.spike(STATIC, k * 2.5f, 8, 2.5f, 8, 1, 0.5f, 0, k * 0.3f);
            }
            case 8 -> { // Dart: crow-like bird with a spear beak
                r.size(22, 32).tint(0.9f, 0.9f, 1.0f);
                r.p(STATIC, 0, 0, -3, -3, -4, 6, 6, 10, 0, 15, 0);
                r.p(HEAD, 32, 0, -2.5f, -2.5f, -4, 5, 5, 5, 0, 13, -5);
                r.eye(HEAD, -2, -1.5f, -4.9f, 1, 0, 13, -5); r.eye(HEAD, 1, -1.5f, -4.9f, 1, 0, 13, -5);
                r.p(HEAD, 24, 40, -1, 0, -9, 2, 1, 5, 0, 13, -5);
                r.p(FLAP, 40, 16, -15, -0.5f, -4, 15, 1, 9, -3, 13, 0);
                r.p(FLAP, 40, 16, 0, -0.5f, -4, 15, 1, 9, 3, 13, 0);
                r.p(TAIL, 16, 32, -2, -0.5f, 0, 4, 1, 8, 0, 15, 5);
                r.p(LEG_A, 0, 40, -0.5f, 0, -0.5f, 1, 7, 1, -1.5f, 17, 1); r.p(LEG_B, 0, 40, -0.5f, 0, -0.5f, 1, 7, 1, 1.5f, 17, 1);
            }
            case 9 -> { // Swamp: giant frog with bulging eyes and powerful hind legs
                r.size(17, 18).tint(0.8f, 1.0f, 0.8f);
                r.p(STATIC, 0, 0, -5, -4, -6, 10, 7, 12, 0, 20, 0);
                r.p(HEAD, 32, 0, -5, -3, -5, 10, 6, 6, 0, 18, -6);
                r.eye(HEAD, -4.5f, -6, -4, 3, 0, 18, -6); r.eye(HEAD, 1.5f, -6, -4, 3, 0, 18, -6);
                r.mouth(HEAD, -4, 1, -5.9f, 8, 2, 0, 18, -6);
                r.p(LEG_A, 0, 16, -2, 0, -2, 4, 9, 4, -6, 15, 5); r.p(LEG_B, 0, 16, -2, 0, -2, 4, 9, 4, 6, 15, 5);
                r.p(LEG_B, 0, 40, -1, 0, -1, 2, 6, 2, -4, 18, -4); r.p(LEG_A, 0, 40, -1, 0, -1, 2, 6, 2, 4, 18, -4);
                r.p(TAIL, 0, 22, -1, 0, 0, 2, 1, 6, 0, 22, 6);
            }
            case 10 -> { // Blast: round bomb body, crest of fuse spikes, huge mouth
                r.size(24, 18).tint(1.1f, 0.9f, 0.7f);
                r.p(STATIC, 0, 0, -6, -6, -6, 12, 12, 12, 0, 16, 0);
                r.eye(STATIC, -4, -3, -6.9f, 3, 0, 16, 0); r.eye(STATIC, 1, -3, -6.9f, 3, 0, 16, 0);
                r.mouth(STATIC, -4, 1, -6.9f, 8, 3, 0, 16, 0);
                r.spike(SWAY, 0, 10, 0, 7, 2, 0, 0, 0);
                r.spike(SWAY, -3, 10, 0, 5, 2, 0, 0, -0.4f); r.spike(SWAY, 3, 10, 0, 5, 2, 0, 0, 0.4f);
                r.p(LEG_A, 0, 40, -1.5f, 0, -1.5f, 3, 3, 3, -3, 22, 0); r.p(LEG_B, 0, 40, -1.5f, 0, -1.5f, 3, 3, 3, 3, 22, 0);
                arms(r, 7, 14, 6, 3, 40, 16);
            }
            case 11 -> { // Frost: crystalline ice golem
                r.size(28, 26).tint(0.7f, 0.9f, 1.3f);
                legsPair(r, 14, 10, 3.5f, 5, 0, 16);
                r.p(STATIC, 16, 16, -6, 0, -3.5f, 12, 12, 7, 0, 2, 0);
                r.p(HEAD, 0, 0, -3, -6, -3, 6, 6, 6, 0, 2, 0);
                r.eye(HEAD, -2, -4, -3.9f, 2, 0, 2, 0); r.eye(HEAD, 0, -4, -3.9f, 2, 0, 2, 0);
                arms(r, 9, 2, 14, 5, 40, 16);
                for (int k = 0; k < 4; k++) r.spike(STATIC, -4.5f + k * 3, 4 + (k % 2) * 4, 3.5f, 9, 2, 0.5f, 0, (k - 1.5f) * 0.25f);
                r.spike(STATIC, -6, 2, 0, 8, 3, 0, 0, -0.6f); r.spike(STATIC, 6, 2, 0, 8, 3, 0, 0, 0.6f);
            }
            // ================================================= GRADE 2
            case 12 -> { // Bone Reaper: tall skeleton with horned skull and scythe arms
                r.size(40, 20).tint(1.0f, 0.95f, 0.8f);
                r.p(HEAD, 0, 0, -4, -8, -4, 8, 8, 8, 0, -2, 0);
                r.eye(HEAD, -3, -6, -4.9f, 2, 0, -2, 0); r.eye(HEAD, 1, -6, -4.9f, 2, 0, -2, 0);
                r.mouth(HEAD, -3, -2, -4.9f, 6, 2, 0, -2, 0);
                r.pr(HEAD, 32, 0, -1, -6, -1, 2, 6, 2, -3, -9, 0, 0, 0, 0.6f);
                r.pr(HEAD, 32, 0, -1, -6, -1, 2, 6, 2, 3, -9, 0, 0, 0, -0.6f);
                r.p(STATIC, 16, 16, -4, -14, -2, 8, 14, 4, 0, 12, 0);
                for (int k = 0; k < 4; k++) r.p(STATIC, 24, 32, -5, -12 + k * 3, -2.5f, 10, 1, 1, 0, 12, 0);
                r.p(ARM_R, 40, 16, -1, -1, -1, 2, 18, 2, -6, -1, 0); r.p(ARM_R, 24, 40, -0.5f, 16, -8, 1, 2, 9, -6, -1, 0);
                r.p(ARM_L, 40, 16, -1, -1, -1, 2, 18, 2, 6, -1, 0); r.p(ARM_L, 24, 40, -0.5f, 16, -8, 1, 2, 9, 6, -1, 0);
                legsPair(r, 12, 12, 2.5f, 2, 0, 16);
            }
            case 13 -> { // Hex Weaver: hooded floating robe, spinning halo and trailing threads
                r.size(40, 22).hover().tint(0.9f, 0.8f, 1.2f);
                r.p(STATIC, 16, 16, -7, -6, -5, 14, 6, 10, 0, 24, 0);
                r.p(STATIC, 16, 16, -5, -14, -4, 10, 8, 8, 0, 24, 0);
                r.p(STATIC, 16, 16, -4, -22, -3, 8, 8, 6, 0, 24, 0);
                r.p(HEAD, 0, 0, -4, -8, -4, 8, 8, 8, 0, 0, 0);
                r.eye(HEAD, -2.5f, -5, -4.9f, 2, 0, 0, 0); r.eye(HEAD, 0.5f, -5, -4.9f, 2, 0, 0, 0);
                r.spike(HEAD, 0, -8, 0, 7, 4, 0, 0, 0);
                r.p(SPIN, 32, 32, -9, -0.5f, -9, 18, 1, 18, 0, 5, 0);
                arms(r, 5, 6, 12, 2, 40, 16);
                r.tentacles(7, 5, 22, 12, 1, 0, 32);
            }
            case 14 -> { // Void Stalker: faceless giant with a single slit eye
                r.size(56, 12).tint(0.6f, 0.6f, 0.8f);
                legsPair(r, 22, 22, 2.5f, 3, 0, 16);
                r.p(STATIC, 16, 16, -3, -16, -2, 6, 16, 4, 0, 22, 0);
                r.p(STATIC, 16, 16, -1, -6, -1, 2, 6, 2, 0, 6, 0);
                r.p(HEAD, 0, 0, -3, -7, -3, 6, 7, 6, 0, 0, 0);
                r.p(HEAD, 58, 58, -2, -4, -3.9f, 4, 1, 1, 0, 0, 0);
                arms(r, 4.5f, 6, 26, 2, 40, 16);
            }
            case 15 -> { // Spite: floating head with bat wings and a tail
                r.size(26, 30).hover().tint(1.0f, 0.8f, 1.0f);
                r.p(HEAD, 0, 0, -6, -12, -6, 12, 12, 12, 0, 14, 0);
                r.eye(HEAD, -4.5f, -8, -6.9f, 3, 0, 14, 0); r.eye(HEAD, 1.5f, -8, -6.9f, 3, 0, 14, 0);
                r.mouth(HEAD, -4, -3, -6.9f, 8, 3, 0, 14, 0);
                r.p(FLAP, 40, 16, -14, -0.5f, -5, 14, 1, 10, -6, 8, 2); r.p(FLAP, 40, 16, 0, -0.5f, -5, 14, 1, 10, 6, 8, 2);
                arms(r, 4, 14, 6, 2, 40, 16);
                r.p(TAIL, 0, 22, -0.5f, 0, 0, 1, 1, 10, 0, 16, 5);
            }
            case 16 -> { // Ember: floating fire core ringed by spinning flame rods
                r.size(30, 26).hover().tint(1.3f, 0.8f, 0.5f);
                r.p(HEAD, 0, 0, -4, -4, -4, 8, 8, 8, 0, 12, 0);
                r.eye(HEAD, -3, -2, -4.9f, 2, 0, 12, 0); r.eye(HEAD, 1, -2, -4.9f, 2, 0, 12, 0);
                r.mouth(HEAD, -2, 1, -4.9f, 4, 2, 0, 12, 0);
                for (int k = 0; k < 4; k++) r.pr(SPIN, 24, 32, 7, -6, -1, 2, 12, 2, 0, 12, 0, 0, k * 1.5708f, 0);
                for (int k = 0; k < 4; k++) r.pr(SPIN, 24, 32, 4, -2, -1, 1, 7, 1, 0, 12, 0, 0, k * 1.5708f + 0.78f, 0);
                r.spike(SWAY, -2, 8, 0, 6, 2, 0, 0, -0.3f); r.spike(SWAY, 2, 8, 0, 6, 2, 0, 0, 0.3f); r.spike(SWAY, 0, 8, 0, 8, 2, 0, 0, 0);
            }
            case 17 -> { // Hex Priest: tall mitre, wide robe, orbiting plates
                r.size(46, 22).tint(1.2f, 1.0f, 0.7f);
                r.p(STATIC, 16, 16, -7, -14, -4, 14, 14, 8, 0, 24, 0);
                r.p(STATIC, 16, 16, -5, -22, -3, 10, 8, 6, 0, 24, 0);
                r.p(HEAD, 0, 0, -4, -8, -4, 8, 8, 8, 0, 0, 0);
                r.eye(HEAD, -3, -5, -4.9f, 2, 0, 0, 0); r.eye(HEAD, 1, -5, -4.9f, 2, 0, 0, 0);
                r.p(HEAD, 32, 32, -3, -14, -3, 6, 6, 6, 0, -6, 0);
                r.spike(HEAD, 0, -20, 0, 8, 2, 0, 0, 0);
                arms(r, 8, 4, 10, 3, 40, 16);
                r.pr(SPIN, 32, 32, 9, -4, -3, 1, 8, 6, 0, 10, 0, 0, 0, 0);
                r.pr(SPIN, 32, 32, 9, -4, -3, 1, 8, 6, 0, 10, 0, 0, 2.094f, 0);
                r.pr(SPIN, 32, 32, 9, -4, -3, 1, 8, 6, 0, 10, 0, 0, 4.188f, 0);
            }
            // ================================================= GRADE 1
            case 18 -> { // Tusk Terror: boar-bull with upturned tusks and a spiked hump
                r.size(26, 22).tint(1.0f, 0.8f, 0.7f);
                r.p(STATIC, 0, 0, -7, -6, -10, 14, 12, 20, 0, 12, 0);
                r.p(HEAD, 32, 0, -5, -4, -8, 10, 9, 8, 0, 11, -10);
                r.eye(HEAD, -4, -3, -8.9f, 2, 0, 11, -10); r.eye(HEAD, 2, -3, -8.9f, 2, 0, 11, -10);
                r.mouth(HEAD, -3, 2, -8.9f, 6, 2, 0, 11, -10);
                r.pr(HEAD, 24, 40, -1, -8, -1, 2, 8, 2, -4, 3, -8, -0.4f, 0, -0.3f);
                r.pr(HEAD, 24, 40, -1, -8, -1, 2, 8, 2, 4, 3, -8, -0.4f, 0, 0.3f);
                r.p(STATIC, 16, 32, -5, -4, -3, 10, 4, 8, 0, 6, -2);
                for (int k = 0; k < 4; k++) r.spike(STATIC, -3 + (k % 2) * 6, 4, -4 + (k / 2) * 6, 5, 2, 0, 0, 0);
                for (int k = 0; k < 4; k++) r.p((k % 2 == 0) ? LEG_A : LEG_B, 0, 16, -2.5f, 0, -2.5f, 5, 8, 5, (k < 2 ? -4.5f : 4.5f), 16, (k % 2 == 0 ? -7 : 7));
                r.p(TAIL, 0, 22, -1, 0, 0, 2, 1, 6, 0, 8, 10);
            }
            case 19 -> { // Rot Rampager: hunched gorilla with arms to the ground and rotten growths
                r.size(32, 30).tint(0.8f, 1.0f, 0.7f);
                r.p(STATIC, 16, 16, -8, -12, -5, 16, 14, 10, 0, 10, 0);
                r.p(HEAD, 0, 0, -3.5f, -7, -4, 7, 7, 7, 0, -1, -4);
                r.eye(HEAD, -2.5f, -4, -4.9f, 2, 0, -1, -4); r.eye(HEAD, 0.5f, -4, -4.9f, 2, 0, -1, -4);
                r.mouth(HEAD, -3, -1, -4.9f, 6, 2, 0, -1, -4);
                r.p(ARM_R, 40, 16, -3, -2, -3, 6, 22, 6, -11, 0, 0); r.p(ARM_L, 40, 16, -3, -2, -3, 6, 22, 6, 11, 0, 0);
                legsPair(r, 18, 6, 4, 6, 0, 16);
                r.spike(STATIC, -5, -2, 4, 7, 3, 0.2f, 0, -0.3f); r.spike(STATIC, 4, 0, 4, 9, 3, 0.2f, 0, 0.3f);
                r.spike(STATIC, 0, -4, 5, 6, 2, 0.3f, 0, 0);
            }
            case 20 -> { // Rift Walker: four-armed giant whose head splits open
                r.size(42, 24).tint(0.8f, 0.8f, 1.3f);
                legsPair(r, 14, 10, 2.5f, 4, 0, 16);
                r.p(STATIC, 16, 16, -4, 0, -2, 8, 14, 4, 0, 0, 0);
                r.p(HEAD, 0, 0, -4, -8, -2, 4, 8, 8, -2.5f, -2, 0);
                r.p(HEAD, 0, 0, 0, -8, -2, 4, 8, 8, 2.5f, -2, 0);
                r.eye(HEAD, -3, -5, -2.9f, 2, -2.5f, -2, 0); r.eye(HEAD, 1, -5, -2.9f, 2, 2.5f, -2, 0);
                r.mouth(HEAD, -1, -3, -2.9f, 2, 2, 0, -2, 0);
                arms(r, 5, 2, 18, 3, 40, 16);
                r.p(SWAY, 40, 16, -1, 0, -1, 2, 16, 2, -5, 6, 1); r.p(SWAY, 40, 16, -1, 0, -1, 2, 16, 2, 5, 6, 1);
            }
            case 21 -> { // Grave Knight: armoured knight with tower shield and long sword
                r.size(38, 24).tint(0.8f, 0.85f, 1.0f);
                r.p(HEAD, 0, 0, -4, -8, -4, 8, 8, 8, 0, 0, 0);
                r.eye(HEAD, -3, -4, -4.9f, 2, 0, 0, 0); r.eye(HEAD, 1, -4, -4.9f, 2, 0, 0, 0);
                r.pr(HEAD, 24, 32, -1, -8, -1, 2, 8, 2, 0, -8, 3, 0.6f, 0, 0);
                r.p(STATIC, 16, 16, -4.5f, 0, -2.5f, 9, 13, 5, 0, 0, 0);
                r.p(STATIC, 32, 32, -9, -3, -4, 7, 4, 8, 0, 1, 0); r.p(STATIC, 32, 32, 2, -3, -4, 7, 4, 8, 0, 1, 0);
                r.p(ARM_R, 40, 16, -2, 0, -2, 4, 12, 4, -6.5f, 2, 0);
                r.p(ARM_R, 24, 40, -0.5f, 8, -14, 1, 3, 20, -6.5f, 2, 0);
                r.p(ARM_L, 40, 16, -2, 0, -2, 4, 12, 4, 6.5f, 2, 0);
                r.p(ARM_L, 32, 32, 2, -4, -5, 2, 18, 10, 6.5f, 2, 0);
                legsPair(r, 13, 11, 2.5f, 5, 0, 16);
            }
            case 22 -> { // Executioner: hooded brute dragging a giant axe, chains swinging
                r.size(42, 28).tint(0.9f, 0.7f, 0.7f);
                r.p(HEAD, 0, 0, -4, -8, -4, 8, 8, 8, 0, 0, 0);
                r.eye(HEAD, -3, -4, -4.9f, 2, 0, 0, 0); r.eye(HEAD, 1, -4, -4.9f, 2, 0, 0, 0);
                r.p(HEAD, 32, 32, -5, -10, -5, 10, 4, 10, 0, 0, 0);
                r.spike(HEAD, 0, -10, 0, 7, 6, 0, 0, 0);
                r.p(STATIC, 16, 16, -7, 0, -4, 14, 14, 8, 0, 0, 0);
                r.p(ARM_L, 40, 16, -3, -1, -3, 6, 16, 6, 10, 2, 0);
                r.p(ARM_R, 40, 16, -3, -1, -3, 6, 16, 6, -10, 2, 0);
                r.p(ARM_R, 24, 40, -1, 8, -2, 2, 24, 2, -10, 2, 0);
                r.p(ARM_R, 32, 32, -1.5f, 24, -9, 3, 9, 14, -10, 2, 0);
                legsPair(r, 14, 10, 3.5f, 6, 0, 16);
                r.tentacles(4, 6, 12, 10, 1, 0, 32);
            }
            case 23 -> { // Cinder Wraith: floating torso with a mane of flame and burning arms
                r.size(40, 22).hover().tint(1.3f, 0.7f, 0.5f);
                r.p(STATIC, 16, 16, -5, -12, -3, 10, 12, 6, 0, 22, 0);
                r.p(STATIC, 16, 16, -3, -8, -2, 6, 8, 4, 0, 26, 0);
                r.p(HEAD, 0, 0, -4, -8, -4, 8, 8, 8, 0, 10, 0);
                r.eye(HEAD, -3, -5, -4.9f, 2, 0, 10, 0); r.eye(HEAD, 1, -5, -4.9f, 2, 0, 10, 0);
                r.mouth(HEAD, -2, -2, -4.9f, 4, 2, 0, 10, 0);
                for (int k = -3; k <= 3; k++) r.spike(SWAY, k * 1.2f, 3, 2, 10 - Math.abs(k), 2, -0.3f, 0, k * 0.15f);
                r.p(ARM_R, 40, 16, -2, -1, -2, 4, 20, 4, -7, 12, 0); r.p(ARM_L, 40, 16, -2, -1, -2, 4, 20, 4, 7, 12, 0);
                r.tentacles(5, 2, 28, 12, 2, 16, 32);
            }
            // ================================================= SPECIAL GRADE
            case 24 -> { // Mountain Eater: a living volcano with embedded eyes and many small arms
                r.size(46, 34).tint(1.2f, 0.8f, 0.6f);
                r.p(STATIC, 0, 0, -12, -10, -8, 24, 10, 16, 0, 24, 0);
                r.p(STATIC, 16, 16, -9, -10, -6, 18, 10, 12, 0, 14, 0);
                r.p(STATIC, 32, 32, -6, -10, -4, 12, 10, 8, 0, 4, 0);
                r.p(HEAD, 0, 0, -4, -8, -4, 8, 8, 8, 0, -6, 0);
                r.eye(HEAD, -3, -5, -4.9f, 2, 0, -6, 0); r.eye(HEAD, 1, -5, -4.9f, 2, 0, -6, 0);
                r.eye(STATIC, -8, -6, -8.9f, 4, 0, 24, 0); r.eye(STATIC, 4, -6, -8.9f, 4, 0, 24, 0); r.eye(STATIC, -2, -4, -6.9f, 3, 0, 14, 0);
                r.mouth(STATIC, -5, -2, -8.9f, 8, 3, 0, 24, 0);
                for (int k = 0; k < 6; k++) r.pr((k % 2 == 0) ? ARM_R : ARM_L, 40, 16, -1.5f, 0, -1.5f, 3, 10, 3, (k < 3 ? -1 : 1) * (11 - (k % 3) * 2), 20 - (k % 3) * 6, -2, 0, 0, (k < 3 ? 1 : -1) * 0.7f);
                for (int k = -2; k <= 2; k++) r.spike(SWAY, k * 1.6f, -12, 0, 7 - Math.abs(k), 2, 0, 0, k * 0.2f);
                legsPair(r, 24, 0, 6, 8, 0, 16);
            }
            case 25 -> { // Cinder King: crowned four-armed monarch with a flowing cape and sceptre
                r.size(50, 30).tint(1.3f, 0.75f, 0.45f);
                r.p(HEAD, 0, 0, -4, -8, -4, 8, 8, 8, 0, 0, 0);
                r.eye(HEAD, -3, -5, -4.9f, 2, 0, 0, 0); r.eye(HEAD, 1, -5, -4.9f, 2, 0, 0, 0);
                for (int k = 0; k < 6; k++) { double a = k * Math.PI / 3; r.spike(HEAD, (float) Math.cos(a) * 4.5f, -8, (float) Math.sin(a) * 4.5f, 8 + (k % 2) * 3, 2, 0, 0, 0); }
                r.p(STATIC, 16, 16, -6, 0, -3, 12, 14, 6, 0, 0, 0);
                r.p(STATIC, 32, 32, -9, -1, 3, 18, 26, 1, 0, 1, 0);
                r.p(STATIC, 32, 32, -11, -3, -4, 8, 4, 8, 0, 1, 0); r.p(STATIC, 32, 32, 3, -3, -4, 8, 4, 8, 0, 1, 0);
                r.p(ARM_R, 40, 16, -2, 0, -2, 4, 16, 4, -8, 2, 0); r.p(ARM_L, 40, 16, -2, 0, -2, 4, 16, 4, 8, 2, 0);
                r.pr(SWAY, 40, 16, -1.5f, 0, -1.5f, 3, 14, 3, -7, 6, 1, -0.3f, 0, 0.5f); r.pr(SWAY, 40, 16, -1.5f, 0, -1.5f, 3, 14, 3, 7, 6, 1, -0.3f, 0, -0.5f);
                r.p(ARM_R, 24, 40, -0.5f, 8, -1, 1, 22, 1, -8, 2, 0);
                r.spike(ARM_R, -8, 28, 0, 5, 3, 0, 0, 0);
                legsPair(r, 14, 10, 3, 5, 0, 16);
            }
            case 26 -> { // Hex Lord: a mass of eyes with orbiting eyeballs and long tentacles
                r.size(44, 30).hover().tint(1.1f, 0.7f, 1.2f);
                r.p(STATIC, 0, 0, -7, -7, -7, 14, 14, 14, 0, 14, 0);
                r.eye(STATIC, -5, -5, -7.9f, 4, 0, 14, 0); r.eye(STATIC, 1, -3, -7.9f, 3, 0, 14, 0); r.eye(STATIC, -2, 2, -7.9f, 3, 0, 14, 0);
                r.mouth(STATIC, -4, 3, -7.9f, 8, 3, 0, 14, 0);
                r.tentacles(8, 4, 20, 20, 2, 16, 32);
                for (int k = 0; k < 3; k++) {
                    r.pr(SPIN, 58, 58, 10, -2, -1, 3, 3, 1, 0, 14, 0, 0, k * 2.094f, 0);
                    r.pr(SPIN, 0, 0, 9.5f, -2.5f, -0.5f, 4, 4, 2, 0, 14, 0, 0, k * 2.094f, 0);
                }
            }
            case 27 -> { // Void Sovereign: a giant floating frame around one enormous eye, with dangling arms
                r.size(50, 36).hover().tint(0.6f, 0.5f, 1.3f);
                r.p(STATIC, 0, 0, -14, -2, -2, 28, 4, 4, 0, 4, 0); r.p(STATIC, 0, 0, -14, -2, -2, 28, 4, 4, 0, 28, 0);
                r.p(STATIC, 0, 0, -2, -14, -2, 4, 28, 4, -14, 16, 0); r.p(STATIC, 0, 0, -2, -14, -2, 4, 28, 4, 14, 16, 0);
                r.p(SPIN, 16, 16, -7, -7, -2, 14, 14, 4, 0, 16, 0);
                r.eye(STATIC, -4, -4, -2.9f, 8, 0, 16, 0);
                for (int k = 0; k < 4; k++) r.p((k % 2 == 0) ? ARM_R : ARM_L, 40, 16, -1, 0, -1, 2, 26, 2, -9 + k * 6, 28, 0);
            }
            case 28 -> { // Plague Beast: three-headed hound
                r.size(26, 24).tint(0.8f, 1.0f, 0.6f);
                r.p(STATIC, 0, 0, -6, -5, -9, 12, 10, 18, 0, 14, 0);
                for (int k = -1; k <= 1; k++) {
                    float px = k * 5f;
                    r.pr(STATIC, 16, 32, -1.5f, -8, -1.5f, 3, 8, 3, px, 10, -8, -0.4f, 0, 0);
                    r.pr(HEAD, 32, 0, -3, -5, -6, 6, 6, 6, px, 4, -11, 0, k * 0.0f, 0);
                    r.eye(HEAD, -2, -3, -6.9f, 2, px, 4, -11); r.eye(HEAD, 0, -3, -6.9f, 2, px, 4, -11);
                    r.mouth(HEAD, -2, 0, -6.9f, 4, 2, px, 4, -11);
                }
                for (int k = 0; k < 4; k++) r.p((k % 2 == 0) ? LEG_A : LEG_B, 0, 16, -2, 0, -2, 4, 10, 4, (k < 2 ? -4.5f : 4.5f), 14, (k % 2 == 0 ? -6 : 6));
                r.p(TAIL, 0, 22, -1, 0, 0, 2, 2, 10, -2, 12, 9); r.p(TAIL, 0, 22, -1, 0, 0, 2, 2, 10, 2, 12, 9);
                for (int k = 0; k < 5; k++) r.spike(STATIC, 0, 9, -6 + k * 3, 5, 2, 0, 0, 0);
            }
            case 29 -> { // Calamity Flame: flaming serpent-dragon with wings
                r.size(32, 38).tint(1.4f, 0.7f, 0.4f);
                for (int k = 0; k < 8; k++) {
                    float sz = 7 - k * 0.55f;
                    r.p(SEG, 0, 0, -sz / 2f, -sz, -sz / 2f, sz, sz, sz, 0, 24, 4 + k * 4);
                }
                r.p(STATIC, 16, 16, -4, -10, -4, 8, 10, 8, 0, 24, 2);
                r.pr(STATIC, 16, 16, -3, -14, -3, 6, 14, 6, 0, 16, -2, -0.3f, 0, 0);
                r.p(HEAD, 32, 0, -4, -6, -7, 8, 7, 9, 0, 6, -6);
                r.eye(HEAD, -3, -4, -7.9f, 2, 0, 6, -6); r.eye(HEAD, 1, -4, -7.9f, 2, 0, 6, -6);
                r.mouth(HEAD, -3, -1, -7.9f, 6, 2, 0, 6, -6);
                r.pr(HEAD, 24, 40, -1, -7, -1, 2, 7, 2, -3, -5, -2, -0.5f, 0, -0.3f);
                r.pr(HEAD, 24, 40, -1, -7, -1, 2, 7, 2, 3, -5, -2, -0.5f, 0, 0.3f);
                r.p(FLAP, 40, 16, -17, -0.5f, -4, 17, 1, 12, -3, 12, 2); r.p(FLAP, 40, 16, 0, -0.5f, -4, 17, 1, 12, 3, 12, 2);
                for (int k = 0; k < 4; k++) r.spike(SWAY, 0, 8, -2 + k * 3, 5, 2, 0.3f, 0, 0);
            }
            default -> { // 30: Finger Bearer — bandaged giant clutching a huge withered finger, one great eye
                r.size(42, 26).tint(1.1f, 0.9f, 1.1f);
                r.p(HEAD, 0, 0, -4.5f, -9, -4.5f, 9, 9, 9, 0, 0, 0);
                r.eye(HEAD, -2, -6, -5.4f, 4, 0, 0, 0);
                r.mouth(HEAD, -4, -1, -5.4f, 8, 2, 0, 0, 0);
                r.p(STATIC, 16, 16, -6, 0, -3, 12, 14, 6, 0, 0, 0);
                for (int k = 0; k < 4; k++) r.p(STATIC, 24, 32, -6.5f, 2 + k * 3, -3.5f, 13, 1, 7, 0, 0, 0);
                r.p(ARM_L, 40, 16, -2.5f, -1, -2.5f, 5, 16, 5, 9, 2, 0);
                r.p(ARM_R, 40, 16, -3, -1, -3, 6, 14, 6, -9.5f, 2, 0);
                r.pr(ARM_R, 24, 32, -1.5f, 10, -12, 3, 3, 16, -9.5f, 2, 0, 0, 0, 0);
                r.pr(ARM_R, 0, 40, -2.5f, 8, -22, 5, 5, 12, -9.5f, 2, 0, 0, 0, 0);
                for (int k = -2; k <= 2; k++) r.spike(STATIC, k * 2.2f, 8, 3, 9, 2, 0.4f, 0, k * 0.25f);
                legsPair(r, 14, 10, 3, 5, 0, 16);
                r.tentacles(4, 5, 12, 10, 1, 0, 32);
            }
        }
        return r;
    }
}
