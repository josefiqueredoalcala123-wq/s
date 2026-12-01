package com.swarmskin.client;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.mojang.blaze3d.vertex.IVertexBuilder;
import net.minecraft.client.entity.player.AbstractClientPlayerEntity;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.entity.Pose;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.vector.Matrix3f;
import net.minecraft.util.math.vector.Matrix4f;

import java.util.Random;

/**
 * Geometria, fisica y dibujo del enjambre. Cada pixel de la skin (64x64) se convierte en un cubito.
 * La textura de la propia skin se usa para dar color (cada cubito apunta a "su" pixel), asi que no hace
 * falta leer pixeles de la GPU.
 */
public class SwarmRenderer {
    public static final float U = 0.9375F / 16.0F; // 1 unidad de modelo en bloques (el jugador se escala 0.9375)

    static final int HEAD = 0, BODY = 1, RARM = 2, LARM = 3, RLEG = 4, LLEG = 5;
    static final float[] PIV_X = {0, 0, -5 * U, 5 * U, -1.9F * U, 1.9F * U};
    static final float[] PIV_Y = {24 * U, 0, 22 * U, 22 * U, 12 * U, 12 * U};

    private static Geo DEF, SLIM;

    public static Geo geo(boolean slim) {
        if (slim) {
            if (SLIM == null) {
                SLIM = new Geo(true);
            }
            return SLIM;
        }
        if (DEF == null) {
            DEF = new Geo(false);
        }
        return DEF;
    }

    public static boolean isSlim(PlayerEntity p) {
        return p instanceof AbstractClientPlayerEntity && "slim".equals(((AbstractClientPlayerEntity) p).getModelName());
    }

    // =========================================================================================== geometria

    public static class Geo {
        static final int MAX = 4096;
        static final float HALF = 0.53F * U;

        int n = 0;
        final float[] rx = new float[MAX], ry = new float[MAX], rz = new float[MAX]; // posicion en reposo (espacio del cuerpo)
        final byte[] part = new byte[MAX];
        final float[] u = new float[MAX], v = new float[MAX];                        // pixel de la skin
        final float[] cx = new float[MAX], cy = new float[MAX], cz = new float[MAX]; // destino cuando eres un cubo
        final float[] dx = new float[MAX], dy = new float[MAX], dz = new float[MAX], rad = new float[MAX]; // slime
        final float[] lag = new float[MAX], delay = new float[MAX], ph = new float[MAX];

        Geo(boolean slim) {
            int aw = slim ? 3 : 4;
            // capa base
            box(HEAD, -4, -8, -4, 8, 8, 8, 0, 0, 0);
            box(BODY, -4, 0, -2, 8, 12, 4, 16, 16, 0);
            box(RARM, slim ? -7 : -8, 0, -2, aw, 12, 4, 40, 16, 0);
            box(LARM, 4, 0, -2, aw, 12, 4, 32, 48, 0);
            box(RLEG, -3.9F, 12, -2, 4, 12, 4, 0, 16, 0);
            box(LLEG, -0.1F, 12, -2, 4, 12, 4, 16, 48, 0);
            // segunda capa (sombrero, chaqueta, mangas, pantalones)
            box(HEAD, -4, -8, -4, 8, 8, 8, 32, 0, 0.7F);
            box(BODY, -4, 0, -2, 8, 12, 4, 16, 32, 0.6F);
            box(RARM, slim ? -7 : -8, 0, -2, aw, 12, 4, 40, 32, 0.6F);
            box(LARM, 4, 0, -2, aw, 12, 4, 48, 48, 0.6F);
            box(RLEG, -3.9F, 12, -2, 4, 12, 4, 0, 32, 0.6F);
            box(LLEG, -0.1F, 12, -2, 4, 12, 4, 0, 48, 0.6F);

            Random r = new Random(1337L);
            for (int i = 0; i < n; i++) {
                // punto al azar en la superficie de un cubo de 0.9 bloques
                int f = r.nextInt(6);
                float a = (r.nextFloat() - 0.5F) * 0.9F;
                float b = (r.nextFloat() - 0.5F) * 0.9F;
                float h = 0.45F;
                switch (f) {
                    case 0: cx[i] = -h; cy[i] = 0.45F + a; cz[i] = b; break;
                    case 1: cx[i] = h; cy[i] = 0.45F + a; cz[i] = b; break;
                    case 2: cy[i] = 0.45F - h; cx[i] = a; cz[i] = b; break;
                    case 3: cy[i] = 0.45F + h; cx[i] = a; cz[i] = b; break;
                    case 4: cz[i] = -h; cx[i] = a; cy[i] = 0.45F + b; break;
                    default: cz[i] = h; cx[i] = a; cy[i] = 0.45F + b; break;
                }
                // direccion al azar para el slime
                double gx = r.nextGaussian(), gy = r.nextGaussian(), gz = r.nextGaussian();
                double l = Math.sqrt(gx * gx + gy * gy + gz * gz) + 1.0E-6D;
                dx[i] = (float) (gx / l);
                dy[i] = (float) (gy / l);
                dz[i] = (float) (gz / l);
                rad[i] = 0.38F + r.nextFloat() * 0.05F;
                float lg = r.nextFloat();
                lag[i] = lg * lg;
                delay[i] = r.nextFloat();
                ph[i] = r.nextFloat() * 6.2832F;
            }
        }

        /** Una caja de la skin. (ax,ay,az) = esquina minima en coordenadas de modelo (y hacia abajo, frente = -z). */
        private void box(int part, float ax, float ay, float az, int w, int h, int d, int u0, int v0, float push) {
            boolean overlay = push > 0.0F;
            for (int i = 0; i < w; i++) {
                for (int j = 0; j < h; j++) {
                    for (int k = 0; k < d; k++) {
                        boolean fx0 = i == 0, fx1 = i == w - 1, fy0 = j == 0, fy1 = j == h - 1, fz0 = k == 0, fz1 = k == d - 1;
                        if (!(fx0 || fx1 || fy0 || fy1 || fz0 || fz1)) {
                            continue;
                        }
                        float mx = ax + i + 0.5F, my = ay + j + 0.5F, mz = az + k + 0.5F;
                        int pxF = u0 + d + i, pyF = v0 + d + j;                       // frente
                        int pxB = u0 + 2 * d + w + (w - 1 - i), pyB = v0 + d + j;     // espalda
                        int pxR = u0 + (d - 1 - k), pyR = v0 + d + j;                 // lado derecho del jugador
                        int pxL = u0 + d + w + k, pyL = v0 + d + j;                   // lado izquierdo
                        int pxT = u0 + d + i, pyT = v0 + (d - 1 - k);                 // arriba
                        int pxD = u0 + d + w + i, pyD = v0 + k;                       // abajo
                        if (!overlay) {
                            // una sola voxel por celda de la superficie
                            if (fz0) add(part, mx, my, mz, pxF, pyF);
                            else if (fz1) add(part, mx, my, mz, pxB, pyB);
                            else if (fx0) add(part, mx, my, mz, pxR, pyR);
                            else if (fx1) add(part, mx, my, mz, pxL, pyL);
                            else if (fy0) add(part, mx, my, mz, pxT, pyT);
                            else add(part, mx, my, mz, pxD, pyD);
                        } else {
                            if (fz0) add(part, mx, my, mz - push, pxF, pyF);
                            if (fz1) add(part, mx, my, mz + push, pxB, pyB);
                            if (fx0) add(part, mx - push, my, mz, pxR, pyR);
                            if (fx1) add(part, mx + push, my, mz, pxL, pyL);
                            if (fy0) add(part, mx, my - push, mz, pxT, pyT);
                            if (fy1) add(part, mx, my + push, mz, pxD, pyD);
                        }
                    }
                }
            }
        }

        private void add(int p, float mx, float my, float mz, int px, int py) {
            if (n >= MAX) {
                return;
            }
            rx[n] = mx * U;
            ry[n] = (24.0F - my) * U;
            rz[n] = -mz * U;
            part[n] = (byte) p;
            u[n] = (px + 0.5F) / 64.0F;
            v[n] = (py + 0.5F) / 64.0F;
            n++;
        }
    }

    // =========================================================================================== instancia por jugador

    public static class Swarm {
        final Geo g;
        public final boolean slim;
        final float[] ox, oy, oz, vx, vy, vz, wait;
        final byte[] mode; // 0 = resorte, 1 = caida libre (salpicadura), 2 = esperando para salir volando
        final Random rnd = new Random();

        boolean hasLast;
        long lastNs;
        double lx, ly, lz;
        float time, cubeT, blobT;
        public float amt, phase;
        double peakY;
        boolean wasGround = true;

        public Swarm(boolean slim) {
            this.slim = slim;
            this.g = geo(slim);
            int n = g.n;
            ox = new float[n]; oy = new float[n]; oz = new float[n];
            vx = new float[n]; vy = new float[n]; vz = new float[n];
            wait = new float[n];
            mode = new byte[n];
        }

        static float approach(float cur, float target, float step) {
            if (cur < target) return Math.min(target, cur + step);
            return Math.max(target, cur - step);
        }

        /** Avanza la simulacion un frame (se llama una vez por frame y jugador). */
        public void update(PlayerEntity p, float pt, boolean climb) {
            long now = System.nanoTime();
            float dt = hasLast ? (now - lastNs) / 1.0E9F : 0.016F;
            if (hasLast && dt < 0.0004F) {
                return; // mismo frame (segunda pasada de render)
            }
            dt = Math.min(dt, 0.05F);
            lastNs = now;
            time += dt;

            double px = p.xo + (p.getX() - p.xo) * pt;
            double py = p.yo + (p.getY() - p.yo) * pt;
            double pz = p.zo + (p.getZ() - p.zo) * pt;
            double ddx = 0, ddy = 0, ddz = 0;
            if (hasLast) {
                ddx = px - lx;
                ddy = py - ly;
                ddz = pz - lz;
            }
            hasLast = true;
            lx = px;
            ly = py;
            lz = pz;
            if (ddx * ddx + ddy * ddy + ddz * ddz > 9.0D) { // teletransporte: no dejar estela
                ddx = 0;
                ddy = 0;
                ddz = 0;
            }

            // velocidad -> animacion de piernas y brazos
            float hs = (float) (Math.sqrt(ddx * ddx + ddz * ddz) / dt / 20.0D); // bloques por tick
            amt += (Math.min(1.0F, hs * 4.0F) - amt) * Math.min(1.0F, dt * 10.0F);
            phase += amt * dt * 20.0F;

            // aterrizaje -> salpicadura
            boolean ground = p.isOnGround();
            if (!ground) {
                peakY = wasGround ? py : Math.max(peakY, py);
            } else if (!wasGround) {
                float fall = (float) (peakY - py);
                if (fall > 2.5F && !p.isInWater()) {
                    splash(fall);
                }
            }
            wasGround = ground;

            boolean crouch = p.getPose() == Pose.CROUCHING;
            cubeT = approach(cubeT, (crouch && !climb) ? 1.0F : 0.0F, dt * 3.0F);
            blobT = approach(blobT, climb ? 1.0F : 0.0F, dt * 3.0F);

            float k = (p.isSprinting() ? 1.0F : 0.25F) * (1.0F - Math.max(cubeT, blobT));
            final float K = 70.0F, C = 11.0F;
            for (int i = 0; i < g.n; i++) {
                byte m = mode[i];
                if (m == 0) {
                    float t = g.lag[i] * k;
                    ox[i] -= (float) ddx * t;
                    oy[i] -= (float) ddy * t;
                    oz[i] -= (float) ddz * t;
                    vx[i] += (-K * ox[i] - C * vx[i]) * dt;
                    vy[i] += (-K * oy[i] - C * vy[i]) * dt;
                    vz[i] += (-K * oz[i] - C * vz[i]) * dt;
                    ox[i] += vx[i] * dt;
                    oy[i] += vy[i] * dt;
                    oz[i] += vz[i] * dt;
                } else if (m == 2) {
                    wait[i] -= dt;
                    if (wait[i] <= 0.0F) {
                        mode[i] = 0;
                    }
                } else {
                    wait[i] -= dt;
                    vy[i] -= 14.0F * dt;
                    ox[i] += vx[i] * dt;
                    oy[i] += vy[i] * dt;
                    oz[i] += vz[i] * dt;
                    float yrel = g.ry[i] + oy[i];
                    if (yrel < 0.03F && vy[i] < 0.0F) { // rebota en el suelo
                        oy[i] = 0.03F - g.ry[i];
                        vy[i] = -vy[i] * 0.45F;
                        vx[i] *= 0.75F;
                        vz[i] *= 0.75F;
                    }
                    if (wait[i] <= 0.0F) {
                        mode[i] = 0; // vuelve volando "uno a uno"
                    }
                }
            }
        }

        /** La parte baja del cuerpo salpica por el suelo; cuanto mas alta la caida, mas desastre. */
        public void splash(float fall) {
            float f = Math.min(fall, 14.0F);
            float height = Math.min(0.5F + f * 0.12F, 1.4F);
            float prob = 0.35F + 0.1F * Math.min(f, 5.0F);
            for (int i = 0; i < g.n; i++) {
                if (g.ry[i] < height && rnd.nextFloat() < prob) {
                    float sp = (0.8F + rnd.nextFloat() * 1.6F) * (0.6F + f * 0.12F);
                    double a = rnd.nextDouble() * Math.PI * 2.0D;
                    vx[i] = (float) Math.cos(a) * sp;
                    vz[i] = (float) Math.sin(a) * sp;
                    vy[i] = (1.2F + rnd.nextFloat() * 2.2F) * (0.6F + f * 0.08F);
                    wait[i] = 1.0F + rnd.nextFloat() * 2.0F;
                    mode[i] = 1;
                }
            }
        }

        /** Los voxeles salen desde (dx,dy,dz) relativo a la posicion actual y vuelan hasta el cuerpo. */
        public void fly(double dx, double dy, double dz) {
            for (int i = 0; i < g.n; i++) {
                ox[i] = (float) dx + (rnd.nextFloat() - 0.5F) * 0.3F;
                oy[i] = (float) dy + (rnd.nextFloat() - 0.5F) * 0.3F;
                oz[i] = (float) dz + (rnd.nextFloat() - 0.5F) * 0.3F;
                vx[i] = 0;
                vy[i] = 0;
                vz[i] = 0;
                wait[i] = rnd.nextFloat() * 0.4F;
                mode[i] = 2;
            }
        }

        /**
         * Dibuja el enjambre. La matriz debe estar en los pies del jugador.
         *
         * @param offsets false = sin fisica ni formas (se usa para el fantasma de la transferencia)
         */
        public void draw(MatrixStack ms, IVertexBuilder vb, int light, float yawDeg, float headRelDeg, float pitchDeg,
                         boolean offsets, int r, int gr, int b, int a) {
            MatrixStack.Entry en = ms.last();
            Matrix4f pose = en.pose();
            Matrix3f nrm = en.normal();

            float yaw = (float) Math.toRadians(yawDeg);
            float cyw = (float) Math.cos(yaw), syw = (float) Math.sin(yaw);
            float hy = (float) Math.toRadians(headRelDeg);
            float chy = (float) Math.cos(hy), shy = (float) Math.sin(hy);
            float pa = -(float) Math.toRadians(pitchDeg); // mirar hacia abajo = angulo negativo en mi convencion
            float cpa = (float) Math.cos(pa), spa = (float) Math.sin(pa);

            float c = (float) Math.cos(phase * 0.6662F);
            float[] ang = new float[6];
            ang[RARM] = c * amt;
            ang[LARM] = -c * amt;
            ang[RLEG] = -c * 1.4F * amt;
            ang[LLEG] = c * 1.4F * amt;
            float[] ca = new float[6], sa = new float[6];
            for (int i = 0; i < 6; i++) {
                ca[i] = (float) Math.cos(ang[i]);
                sa[i] = (float) Math.sin(ang[i]);
            }

            float idle = offsets ? Math.max(0.0F, 1.0F - amt * 3.0F) : 0.5F;
            float ct = offsets ? cubeT : 0.0F;
            float bt = offsets ? blobT : 0.0F;
            float size = Geo.HALF * (1.0F + 0.45F * Math.max(ct, bt));
            boolean morph = ct > 0.0F || bt > 0.0F;

            for (int i = 0; i < g.n; i++) {
                float x = g.rx[i], y = g.ry[i], z = g.rz[i];
                int pt = g.part[i];

                if (pt == HEAD) {
                    float ry_ = y - PIV_Y[HEAD];
                    float y2 = ry_ * cpa + z * spa;
                    float z2 = z * cpa - ry_ * spa;
                    float x3 = x * chy - z2 * shy;
                    float z3 = x * shy + z2 * chy;
                    x = x3;
                    y = y2 + PIV_Y[HEAD];
                    z = z3;
                } else if (pt >= RARM) {
                    float ry_ = y - PIV_Y[pt];
                    float y2 = ry_ * ca[pt] + z * sa[pt];
                    float z2 = z * ca[pt] - ry_ * sa[pt];
                    y = y2 + PIV_Y[pt];
                    z = z2;
                }

                if (morph) {
                    float e1 = ease(clamp01(ct * 1.6F - g.delay[i] * 0.6F));
                    x += (g.cx[i] - x) * e1;
                    y += (g.cy[i] - y) * e1;
                    z += (g.cz[i] - z) * e1;
                    float e2 = ease(clamp01(bt * 1.6F - g.delay[i] * 0.6F));
                    if (e2 > 0.0F) {
                        float wob = 1.0F + 0.1F * (float) Math.sin(time * 5.0F + g.ph[i] * 3.0F);
                        float bx = g.dx[i] * g.rad[i] * wob;
                        float by = 0.42F + g.dy[i] * g.rad[i] * wob * 0.85F;
                        float bz = g.dz[i] * g.rad[i] * wob;
                        x += (bx - x) * e2;
                        y += (by - y) * e2;
                        z += (bz - z) * e2;
                    }
                }

                float wx = x * cyw - z * syw;
                float wz = x * syw + z * cyw;
                float wy = y;

                if (offsets) {
                    wx += ox[i];
                    wy += oy[i];
                    wz += oz[i];
                }
                float ph = g.ph[i];
                wx += (float) Math.sin(time * 1.3F + ph) * 0.012F * idle;
                wy += (float) Math.sin(time * 1.9F + ph * 1.7F) * 0.012F * idle;
                wz += (float) Math.cos(time * 1.1F + ph * 0.7F) * 0.012F * idle;

                cube(vb, pose, nrm, wx, wy, wz, size, g.u[i], g.v[i], r, gr, b, a, light);
            }
        }
    }

    // =========================================================================================== utilidades

    private static float clamp01(float v) {
        return v < 0.0F ? 0.0F : (v > 1.0F ? 1.0F : v);
    }

    private static float ease(float t) {
        return t * t * (3.0F - 2.0F * t);
    }

    private static final float[][] FACE = {
            {0, 1, 0, -1, 1, -1, -1, 1, 1, 1, 1, 1, 1, 1, -1},
            {0, -1, 0, -1, -1, -1, 1, -1, -1, 1, -1, 1, -1, -1, 1},
            {1, 0, 0, 1, -1, -1, 1, 1, -1, 1, 1, 1, 1, -1, 1},
            {-1, 0, 0, -1, -1, -1, -1, -1, 1, -1, 1, 1, -1, 1, -1},
            {0, 0, 1, -1, -1, 1, 1, -1, 1, 1, 1, 1, -1, 1, 1},
            {0, 0, -1, -1, -1, -1, -1, 1, -1, 1, 1, -1, 1, -1, -1}
    };

    private static void cube(IVertexBuilder vb, Matrix4f m, Matrix3f n, float x, float y, float z, float h,
                             float u, float v, int r, int g, int b, int a, int light) {
        for (float[] f : FACE) {
            for (int k = 0; k < 4; k++) {
                int o = 3 + k * 3;
                vb.vertex(m, x + f[o] * h, y + f[o + 1] * h, z + f[o + 2] * h)
                        .color(r, g, b, a)
                        .uv(u, v)
                        .overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(light)
                        .normal(n, f[0], f[1], f[2])
                        .endVertex();
            }
        }
    }
}
