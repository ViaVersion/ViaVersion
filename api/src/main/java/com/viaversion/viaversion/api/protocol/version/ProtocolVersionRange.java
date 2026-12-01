/*
 * This file is part of ViaVersion - https://github.com/ViaVersion/ViaVersion
 * Copyright (C) 2016-2026 ViaVersion and contributors
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package com.viaversion.viaversion.api.protocol.version;

import com.google.common.collect.BoundType;
import com.google.common.collect.Range;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.checkerframework.checker.nullness.qual.Nullable;

/**
 * Wrapper class file for {@link Range} to support multiple ranges. This class is used to
 * compare {@link ProtocolVersion} objects.
 */
public class ProtocolVersionRange {

    private List<Range<ProtocolVersion>> ranges;

    private ProtocolVersionRange(final List<Range<ProtocolVersion>> ranges) {
        if (ranges != null) {
            this.ranges = new ArrayList<>(ranges);
        }
    }

    /**
     * Returns a range that contains all versions. Adding new ranges to this range is not supported.
     *
     * @return the range
     */
    public static ProtocolVersionRange all() {
        return new ProtocolVersionRange(null);
    }

    /**
     * Returns a range that contains all versions between and including the given versions.
     *
     * @param min the version
     * @param max the version
     * @return the range
     */
    public static ProtocolVersionRange of(final ProtocolVersion min, final ProtocolVersion max) {
        return new ProtocolVersionRange(Collections.singletonList(Range.closed(min, max)));
    }

    /**
     * Returns a range that contains only the given version.
     *
     * @param range the version
     * @return the range
     */
    public static ProtocolVersionRange of(final Range<ProtocolVersion> range) {
        return new ProtocolVersionRange(Collections.singletonList(range));
    }

    /**
     * Returns a range that contains only the given version. The list can be immutable.
     *
     * @param ranges the version
     * @return the range
     */
    public static ProtocolVersionRange of(final List<Range<ProtocolVersion>> ranges) {
        return new ProtocolVersionRange(ranges);
    }

    /**
     * Returns a range that contains only the given version.
     *
     * @param version the version
     * @return the range
     *
     */
    public static ProtocolVersionRange singleton(final ProtocolVersion version) {
        return new ProtocolVersionRange(Collections.singletonList(Range.singleton(version)));
    }

    /**
     * Returns a range that contains all versions equal to or newer than the given version.
     *
     * @param version the version
     * @return the range
     */
    public static ProtocolVersionRange andNewer(final ProtocolVersion version) {
        return new ProtocolVersionRange(Collections.singletonList(Range.atLeast(version)));
    }

    /**
     * Returns a range that contains all versions equal to or older than the given version.
     *
     * @param version the version
     * @return the range
     */
    public static ProtocolVersionRange andOlder(final ProtocolVersion version) {
        return new ProtocolVersionRange(Collections.singletonList(Range.atMost(version)));
    }

    /**
     * Adds a new range to this range. This method is only available if the range is not already containing all versions.
     *
     * @param range the range to add
     * @return this range
     */
    public ProtocolVersionRange add(final Range<ProtocolVersion> range) {
        if (ranges == null) {
            throw new UnsupportedOperationException("Range already contains all versions. Cannot add a new range.");
        }
        ranges.add(range);
        return this;
    }

    /**
     * Adds all ranges from the given range to this range. This method is only available if the range is not already containing all versions.
     *
     * @param range the range to add
     * @return this range
     */
    public ProtocolVersionRange add(final ProtocolVersionRange range) {
        if (ranges == null) {
            throw new UnsupportedOperationException("Range already contains all versions. Cannot add a new range.");
        }
        if (range.ranges != null) {
            ranges.addAll(range.ranges);
        } else {
            ranges = null;
        }
        return this;
    }

    /**
     * Checks if the given version is included in this range.
     *
     * @param version the version
     * @return {@code true} if the version is included
     */
    public boolean contains(final ProtocolVersion version) {
        if (this.ranges == null) return true;
        for (Range<ProtocolVersion> range : this.ranges) {
            if (range.contains(version)) return true;
        }
        return false;
    }

    /**
     * Gets the minimum version in this range. If there are multiple ranges, the lowest minimum is returned.
     *
     * @return the minimum version, or null if there is no minimum
     */
    public @Nullable ProtocolVersion getMin() {
        ProtocolVersion min = null;
        if (this.ranges != null) {
            for (Range<ProtocolVersion> range : this.ranges) {
                if (range.hasLowerBound()) {
                    ProtocolVersion rangeMin = range.lowerEndpoint();
                    if (min == null || rangeMin.compareTo(min) < 0) {
                        min = rangeMin;
                    }
                }
            }
        }
        return min;
    }

    /**
     * Gets the maximum version in this range. If there are multiple ranges, the highest maximum is returned.
     *
     * @return the maximum version, or null if there is no maximum
     */
    public @Nullable ProtocolVersion getMax() {
        ProtocolVersion max = null;
        if (this.ranges != null) {
            for (Range<ProtocolVersion> range : this.ranges) {
                if (range.hasUpperBound()) {
                    ProtocolVersion rangeMax = range.upperEndpoint();
                    if (max == null || rangeMax.compareTo(max) > 0) {
                        max = rangeMax;
                    }
                }
            }
        }
        return max;
    }

    @Override
    public String toString() {
        if (this.ranges != null) {
            StringBuilder rangeString = new StringBuilder();
            int i = 0;
            for (Range<ProtocolVersion> range : this.ranges) {
                i++;
                rangeString.append(rangeToString(range));
                if (i != this.ranges.size()) {
                    rangeString.append(", ");
                }
            }
            return rangeString.toString();
        }
        return "*";
    }

    private static String rangeToString(final Range<ProtocolVersion> range) {
        if (!range.hasLowerBound() && !range.hasUpperBound()) {
            return "*";
        }
        if (!range.hasLowerBound()) {
            return (range.upperBoundType() == BoundType.CLOSED ? "<= " : "< ") + range.upperEndpoint().getName();
        }
        if (!range.hasUpperBound()) {
            return (range.lowerBoundType() == BoundType.CLOSED ? ">= " : "> ") + range.lowerEndpoint().getName();
        }

        final ProtocolVersion min = range.lowerEndpoint();
        final ProtocolVersion max = range.upperEndpoint();
        final boolean lowerClosed = range.lowerBoundType() == BoundType.CLOSED;
        final boolean upperClosed = range.upperBoundType() == BoundType.CLOSED;
        if (lowerClosed && upperClosed) {
            return min.equals(max) ? min.getName() : min.getName() + " - " + max.getName();
        }
        return (lowerClosed ? "[" : "(") + min.getName() + " - " + max.getName() + (upperClosed ? "]" : ")");
    }

    @Override
    public boolean equals(final Object object) {
        if (this == object) return true;
        if (object == null || getClass() != object.getClass()) return false;
        ProtocolVersionRange that = (ProtocolVersionRange) object;
        return Objects.equals(ranges, that.ranges);
    }

    @Override
    public int hashCode() {
        return Objects.hash(ranges);
    }

    /**
     * Parses a range from a string generated by {@link #toString()}.
     *
     * @param str the string
     * @return the range
     */
    public static ProtocolVersionRange fromString(final String str) {
        if ("*".equals(str)) return all();
        else if (str.contains(",")) {
            String[] rangeParts = str.split(", ");
            ProtocolVersionRange versionRange = null;

            for (String part : rangeParts) {
                if (versionRange == null) versionRange = of(parseSinglePart(part));
                else versionRange.add(parseSinglePart(part));
            }
            return versionRange;
        } else {
            return of(parseSinglePart(str));
        }
    }

    private static Range<ProtocolVersion> parseSinglePart(String part) {
        if ("*".equals(part)) return Range.all();
        if (part.startsWith("<= ")) return Range.atMost(ProtocolVersion.getClosest(part.substring(3)));
        if (part.startsWith(">= ")) return Range.atLeast(ProtocolVersion.getClosest(part.substring(3)));
        if (part.startsWith("< ")) return Range.lessThan(ProtocolVersion.getClosest(part.substring(2)));
        if (part.startsWith("> ")) return Range.greaterThan(ProtocolVersion.getClosest(part.substring(2)));
        if (part.contains(" - ")) {
            BoundType lowerType = BoundType.CLOSED;
            BoundType upperType = BoundType.CLOSED;
            final char first = part.charAt(0);
            if (first == '(' || first == '[') {
                lowerType = first == '(' ? BoundType.OPEN : BoundType.CLOSED;
                part = part.substring(1);
            }
            final char last = part.charAt(part.length() - 1);
            if (last == ')' || last == ']') {
                upperType = last == ')' ? BoundType.OPEN : BoundType.CLOSED;
                part = part.substring(0, part.length() - 1);
            }

            final String[] rangeParts = part.split(" - ");
            final ProtocolVersion min = ProtocolVersion.getClosest(rangeParts[0]);
            final ProtocolVersion max = ProtocolVersion.getClosest(rangeParts[1]);
            return Range.range(min, lowerType, max, upperType);
        }
        return Range.singleton(ProtocolVersion.getClosest(part));
    }

}
