/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  org.springframework.http.HttpStatus
 *  org.springframework.stereotype.Service
 */
package campus.melody.service;

import campus.melody.web.BusinessException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class GpaCalculatorService {
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final MathContext MATH_CONTEXT = new MathContext(16, RoundingMode.HALF_UP);

    public Result calculate(String rawSubject, BigDecimal target, List<Assessment> assessments) {
        String targetMessage;
        TargetStatus targetStatus;
        String subject;
        String string = subject = rawSubject == null ? "" : rawSubject.strip();
        if (subject.isEmpty() || subject.length() > 80) {
            throw GpaCalculatorService.invalid("\u8bfe\u7a0b\u540d\u79f0\u4e0d\u80fd\u4e3a\u7a7a\uff0c\u4e14\u4e0d\u80fd\u8d85\u8fc7 80 \u4e2a\u5b57\u7b26 / Enter a subject name (max. 80 characters)");
        }
        GpaCalculatorService.validateNumber(target, "\u76ee\u6807\u5206\u6570 / Target", true, 2);
        if (assessments == null || assessments.isEmpty() || assessments.size() > 100) {
            throw GpaCalculatorService.invalid("\u8bf7\u586b\u5199 1\u2013100 \u4e2a\u8003\u6838\u9879\u76ee / Add between 1 and 100 assessments");
        }
        ArrayList<Assessment> cleanItems = new ArrayList<Assessment>(assessments.size());
        HashSet<String> names = new HashSet<String>();
        BigDecimal plannedWeight = ZERO;
        BigDecimal weightedScore = ZERO;
        BigDecimal completedWeight = ZERO;
        int completedCount = 0;
        int finalExams = 0;
        for (int index = 0; index < assessments.size(); ++index) {
            String name;
            Assessment item = assessments.get(index);
            String label = "\u7b2c " + (index + 1) + " \u9879 / Assessment " + (index + 1);
            if (item == null) {
                throw GpaCalculatorService.invalid(label + " \u4e0d\u80fd\u4e3a\u7a7a / cannot be empty");
            }
            String string2 = name = item.name() == null ? "" : item.name().strip();
            if (name.isEmpty() || name.length() > 80) {
                throw GpaCalculatorService.invalid(label + "\uff1a\u9879\u76ee\u540d\u79f0\u4e0d\u80fd\u4e3a\u7a7a\uff0c\u4e14\u4e0d\u80fd\u8d85\u8fc7 80 \u4e2a\u5b57\u7b26 / enter a name (max. 80 characters)");
            }
            if (item.category() == null) {
                throw GpaCalculatorService.invalid(label + "\uff1a\u8bf7\u9009\u62e9\u9879\u76ee\u7c7b\u522b / select a category");
            }
            GpaCalculatorService.validateNumber(item.weight(), label + " \u6743\u91cd / weight", false, 2);
            if (item.score() != null) {
                GpaCalculatorService.validateNumber(item.score(), label + " \u5206\u6570 / score", true, 2);
            }
            if (!names.add(name.toLowerCase(Locale.ROOT))) {
                throw GpaCalculatorService.invalid("\u9879\u76ee\u540d\u79f0\u4e0d\u80fd\u91cd\u590d\uff1a" + name + " / Duplicate assessment name: " + name);
            }
            if (item.category() == Category.FINAL_EXAM && ++finalExams > 1) {
                throw GpaCalculatorService.invalid("Final Exam \u53ea\u80fd\u6dfb\u52a0\u4e00\u6b21 / Only one Final Exam is allowed");
            }
            plannedWeight = plannedWeight.add(item.weight());
            if (item.score() != null) {
                weightedScore = weightedScore.add(item.score().multiply(item.weight()));
                completedWeight = completedWeight.add(item.weight());
                ++completedCount;
            }
            cleanItems.add(new Assessment(name, item.category(), item.weight(), item.score()));
        }
        if (plannedWeight.compareTo(ONE_HUNDRED) > 0) {
            throw GpaCalculatorService.invalid("\u6743\u91cd\u5408\u8ba1 " + plannedWeight.stripTrailingZeros().toPlainString() + "%\uff0c\u4e0d\u80fd\u8d85\u8fc7 100% / Total weight cannot exceed 100%");
        }
        if (completedCount == 0) {
            throw GpaCalculatorService.invalid("\u8bf7\u81f3\u5c11\u4e3a\u4e00\u4e2a\u9879\u76ee\u586b\u5199\u5df2\u5b8c\u6210\u5206\u6570\uff1b\u672a\u8003\u9879\u76ee\u8bf7\u7559\u7a7a / Enter at least one completed score");
        }
        BigDecimal remainingWeight = ONE_HUNDRED.subtract(completedWeight);
        BigDecimal unassignedWeight = ONE_HUNDRED.subtract(plannedWeight);
        BigDecimal currentGrade = weightedScore.divide(completedWeight, MATH_CONTEXT);
        BigDecimal maximumPossible = weightedScore.add(remainingWeight.multiply(ONE_HUNDRED)).divide(ONE_HUNDRED, MATH_CONTEXT);
        BigDecimal required = null;
        if (remainingWeight.compareTo(ZERO) == 0) {
            BigDecimal finalGrade = weightedScore.divide(ONE_HUNDRED, MATH_CONTEXT);
            targetStatus = finalGrade.compareTo(target) >= 0 ? TargetStatus.ALREADY_REACHED : TargetStatus.NOT_POSSIBLE;
            targetMessage = targetStatus == TargetStatus.ALREADY_REACHED ? "\u6240\u6709\u9879\u76ee\u5df2\u5b8c\u6210\uff0c\u4f60\u5df2\u8fbe\u5230\u76ee\u6807\u3002 / All assessments are complete; target reached." : "\u6240\u6709\u9879\u76ee\u5df2\u5b8c\u6210\uff0c\u6700\u7ec8\u6210\u7ee9\u4f4e\u4e8e\u76ee\u6807\u3002 / All assessments are complete; the final grade is below target.";
        } else {
            required = target.multiply(ONE_HUNDRED).subtract(weightedScore).divide(remainingWeight, MATH_CONTEXT);
            if (required.compareTo(ZERO) <= 0) {
                targetStatus = TargetStatus.ALREADY_REACHED;
                targetMessage = "\u5373\u4f7f\u5269\u4f59\u9879\u76ee\u5f97 0 \u5206\uff0c\u4f60\u4e5f\u80fd\u8fbe\u5230\u76ee\u6807\u3002 / Target secured even with 0 on remaining work.";
            } else if (required.compareTo(ONE_HUNDRED) > 0) {
                targetStatus = TargetStatus.NOT_POSSIBLE;
                targetMessage = "\u5373\u4f7f\u5269\u4f59\u9879\u76ee\u5168\u90e8\u5f97 100 \u5206\uff0c\u4e5f\u65e0\u6cd5\u8fbe\u5230\u8be5\u76ee\u6807\u3002 / Target is not mathematically reachable.";
            } else {
                targetStatus = TargetStatus.ON_TRACK;
                targetMessage = unassignedWeight.compareTo(ZERO) > 0 ? "\u5269\u4f59\u5df2\u89c4\u5212\u6743\u91cd\u4e3a " + remainingWeight.stripTrailingZeros().toPlainString() + "%\uff0c\u53e6\u6709 " + unassignedWeight.stripTrailingZeros().toPlainString() + "% \u672a\u5206\u914d\uff1b\u4e24\u8005\u90fd\u9700\u8fbe\u5230\u6240\u5217\u5e73\u5747\u5206\u3002 / This average applies to all remaining course weight, including unassigned weight." : "\u5269\u4f59\u9879\u76ee\u9700\u8981\u8fbe\u5230\u7684\u52a0\u6743\u5e73\u5747\u5206\u3002 / Required weighted average on remaining work.";
            }
        }
        return new Result(subject, GpaCalculatorService.round(target), GpaCalculatorService.round(currentGrade), GpaCalculatorService.level(currentGrade), GpaCalculatorService.round(completedWeight), GpaCalculatorService.round(plannedWeight), GpaCalculatorService.round(unassignedWeight), GpaCalculatorService.round(remainingWeight), GpaCalculatorService.round(maximumPossible), required == null ? null : GpaCalculatorService.round(required), targetStatus, targetMessage, completedCount, cleanItems.size());
    }

    private static void validateNumber(BigDecimal value, String label, boolean allowZero, int maxScale) {
        boolean invalidRange;
        if (value == null) {
            throw GpaCalculatorService.invalid(label + " \u4e0d\u80fd\u4e3a\u7a7a / is required");
        }
        invalidRange = allowZero
                ? value.compareTo(ZERO) < 0 || value.compareTo(ONE_HUNDRED) > 0
                : value.compareTo(ZERO) <= 0 || value.compareTo(ONE_HUNDRED) > 0;
        if (invalidRange) {
            throw GpaCalculatorService.invalid(label + (allowZero ? " \u5fc5\u987b\u5728 0\u2013100 \u4e4b\u95f4 / must be between 0 and 100" : " \u5fc5\u987b\u5927\u4e8e 0 \u4e14\u4e0d\u8d85\u8fc7 100 / must be greater than 0 and at most 100"));
        }
        if (value.stripTrailingZeros().scale() > maxScale) {
            throw GpaCalculatorService.invalid(label + " \u6700\u591a\u4fdd\u7559 " + maxScale + " \u4f4d\u5c0f\u6570 / supports at most " + maxScale + " decimal places");
        }
    }

    private static String level(BigDecimal grade) {
        if (grade.compareTo(new BigDecimal("80")) >= 0) {
            return "4";
        }
        if (grade.compareTo(new BigDecimal("70")) >= 0) {
            return "3";
        }
        if (grade.compareTo(new BigDecimal("60")) >= 0) {
            return "2";
        }
        if (grade.compareTo(new BigDecimal("50")) >= 0) {
            return "1";
        }
        return "R";
    }

    private static BigDecimal round(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, message);
    }

    public record Assessment(String name, Category category, BigDecimal weight, BigDecimal score) {
    }

    public static enum Category {
        QUIZ,
        ASSIGNMENT,
        PROJECT,
        TEST,
        FINAL_EXAM;

    }

    public static enum TargetStatus {
        ON_TRACK,
        ALREADY_REACHED,
        NOT_POSSIBLE;

    }

    public record Result(String subject, BigDecimal target, BigDecimal currentGrade, String level, BigDecimal completedWeight, BigDecimal plannedWeight, BigDecimal unassignedWeight, BigDecimal remainingWeight, BigDecimal maximumPossible, BigDecimal requiredRemainingAverage, TargetStatus targetStatus, String targetMessage, int completedCount, int assessmentCount) {
    }
}
