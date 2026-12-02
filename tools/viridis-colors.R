#!/usr/bin/env Rscript
# Computes the viridis accent colours used by ClockInfo (card titles + icon hour ticks).
#
# The values are already hard-coded in the app; this script only documents where they
# come from and lets you reproduce or change them. Running it is optional.
#
#   Requirements: R and the viridisLite package   install.packages("viridisLite")
#   Usage:        Rscript tools/viridis-colors.R
#
# viridis: Nathaniel J. Smith, Stefan van der Walt, Eric Firing (matplotlib, CC0).
# viridisLite: Simon Garnier et al. (MIT).

if (!requireNamespace("viridisLite", quietly = TRUE)) {
  stop("Package 'viridisLite' is missing. Install it with: install.packages(\"viridisLite\")")
}

n     <- 5      # one colour per card: week, time zone, moon, sun, location
begin <- 0.55   # darker viridis (< 0.55) is below 4.5:1 contrast on the dark cards
card  <- "#1B1F32"

cols <- substr(viridisLite::viridis(n, begin = begin), 1, 7)   # drop the alpha suffix
t    <- seq(begin, 1, length.out = n)

# WCAG 2 contrast ratio against the card background
luminance <- function(hex) {
  c <- grDevices::col2rgb(hex)[, 1] / 255
  c <- ifelse(c <= 0.03928, c / 12.92, ((c + 0.055) / 1.055)^2.4)
  sum(c(0.2126, 0.7152, 0.0722) * c)
}
contrast <- function(a, b) {
  l <- sort(c(luminance(a), luminance(b)), decreasing = TRUE)
  (l[1] + 0.05) / (l[2] + 0.05)
}
ratio <- vapply(cols, contrast, numeric(1), b = card)

cards <- c("Calendar week", "Time zone", "Moon", "Sun", "Location")
cat(sprintf("viridisLite::viridis(%d, begin = %.2f)   [viridisLite %s]\n\n",
            n, begin, as.character(utils::packageVersion("viridisLite"))))
cat(sprintf("  %-14s t = %.4f  %s  %4.1f:1%s\n", cards, t, cols, ratio,
            ifelse(ratio < 4.5, "  <-- below WCAG 4.5:1", "")), sep = "")

cat("\nJava (MainActivity.java):\n")
names <- c("VIRIDIS_1", "VIRIDIS_2", "VIRIDIS_3", "VIRIDIS_4", "VIRIDIS_5")
cat(sprintf("    private static final int %s = 0xFF%s;  // %-13s %4.1f:1\n",
            names, substring(cols, 2), cards, ratio), sep = "")

cat("\nIcon hour ticks (res/drawable/ic_launcher_foreground.xml + docs/img/icon.svg),\n")
cat("clockwise from 12 o'clock:", paste(cols[1:4], collapse = " "), "\n")
