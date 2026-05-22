package com.arthur.vecna.util;

/**
 * Thin (compact) PCA for n << d.
 *
 * For n items of d-dimensional embeddings (n ≈ 21, d = 384):
 *   K = X * Xᵀ  (n×n gram matrix, cheap)
 *   top-2 eigenvectors of K via power iteration
 *   2D scores = sqrt(λ) * eigenvector
 *
 * Returns coordinates normalised to [-1, 1].
 */
public final class PcaUtils {

    private PcaUtils() {}

    public static double[][] project2D(float[][] embeddings) {
        int n = embeddings.length;
        if (n < 2) return new double[n][2];

        int d = embeddings[0].length;

        // 1. Mean-center
        double[] mean = new double[d];
        for (float[] e : embeddings) {
            for (int j = 0; j < d; j++) mean[j] += e[j];
        }
        for (int j = 0; j < d; j++) mean[j] /= n;

        double[][] X = new double[n][d];
        for (int i = 0; i < n; i++)
            for (int j = 0; j < d; j++)
                X[i][j] = embeddings[i][j] - mean[j];

        // 2. Gram matrix K = X * Xᵀ  (n×n)
        double[][] K = new double[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = i; j < n; j++) {
                double dot = 0;
                for (int k = 0; k < d; k++) dot += X[i][k] * X[j][k];
                K[i][j] = dot;
                K[j][i] = dot;
            }
        }

        // 3. Top-2 eigenvectors of K via power iteration + deflation
        double[] v1 = powerIterate(K, n, null);
        double   λ1 = rayleigh(K, v1, n);
        double[] v2 = powerIterate(K, n, v1);
        double   λ2 = rayleigh(K, v2, n);

        // 4. PCA scores: projX = √λ1·v1[i],  projY = √λ2·v2[i]
        double s1 = Math.sqrt(Math.max(0, λ1));
        double s2 = Math.sqrt(Math.max(0, λ2));

        double[][] coords = new double[n][2];
        for (int i = 0; i < n; i++) {
            coords[i][0] = s1 * v1[i];
            coords[i][1] = s2 * v2[i];
        }

        // 5. Normalise to [-1, 1]
        double maxAbs = 1e-9;
        for (double[] c : coords) {
            maxAbs = Math.max(maxAbs, Math.abs(c[0]));
            maxAbs = Math.max(maxAbs, Math.abs(c[1]));
        }
        for (double[] c : coords) {
            c[0] /= maxAbs;
            c[1] /= maxAbs;
        }
        return coords;
    }

    private static double[] powerIterate(double[][] K, int n, double[] deflateBy) {
        // The uniform vector lies in null(K) for mean-centered Gram matrices (row sums = 0),
        // so we use the first basis vector instead.
        double[] v = new double[n];
        v[0] = 1.0;

        for (int iter = 0; iter < 120; iter++) {
            double[] Kv = multiply(K, v, n);
            if (deflateBy != null) {
                double proj = dot(Kv, deflateBy, n);
                for (int i = 0; i < n; i++) Kv[i] -= proj * deflateBy[i];
            }
            double norm = Math.sqrt(dot(Kv, Kv, n));
            if (norm < 1e-12) break;
            for (int i = 0; i < n; i++) v[i] = Kv[i] / norm;
        }
        return v;
    }

    private static double rayleigh(double[][] K, double[] v, int n) {
        double[] Kv = multiply(K, v, n);
        return dot(v, Kv, n);
    }

    private static double[] multiply(double[][] K, double[] v, int n) {
        double[] out = new double[n];
        for (int i = 0; i < n; i++)
            for (int j = 0; j < n; j++)
                out[i] += K[i][j] * v[j];
        return out;
    }

    private static double dot(double[] a, double[] b, int n) {
        double s = 0;
        for (int i = 0; i < n; i++) s += a[i] * b[i];
        return s;
    }
}
