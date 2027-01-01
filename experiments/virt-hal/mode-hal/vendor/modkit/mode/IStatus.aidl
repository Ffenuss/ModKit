// SPDX-License-Identifier: MIT
package vendor.modkit.mode;

@VintfStability
interface IStatus {
    String challenge();
    boolean submit(in byte[] sample);
}
