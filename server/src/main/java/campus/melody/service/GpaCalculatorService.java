package campus.melody.service;

import campus.melody.web.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class GpaCalculatorService {
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final MathContext MATH_CONTEXT = new MathContext(16, RoundingMode.HALF_UP);

    public Result calculate(String rawSubject, BigDecimal target, List<Assessment> assessments) {
        String subject = rawSubject == null ? "" : rawSubject.strip();
        if (subject.isEmpty() || subject.length() > 80) {
            throw invalid("课程名称不能为空，且不能超过 80 个字符 / Enter a subject name (max. 80 characters)");
        }
        validateNumber(target, "目标分数 / Target", true, 2);
        if (assessments == null || assessments.isEmpty() || assessments.size() > 100) {
            throw invalid("请填写 1–100 个考核项目 / Add between 1 and 100 assessments");
        }

        List<Assessment> cleanItems = new ArrayList<>(assessments.size());
        Set<String> names = new HashSet<>();
        BigDecimal plannedWeight = ZERO;
        BigDecimal weightedScore = ZERO;
        BigDecimal completedWeight = ZERO;
        int completedCount = 0;
        int finalExams = 0;

        for (int index = 0; index < assessments.size(); index++) {
            Assessment item = assessments.get(index);
            String label = "第 " + (index + 1) + " 项 / Assessment " + (index + 1);
            if (item == null) {
                throw invalid(label + " 不能为空 / cannot be empty");
            }
            String name = item.name() == null ? "" : item.name().strip();
            if (name.isEmpty() || name.length() > 80) {
                throw invalid(label + "：项目名称不能为空，且不能超过 80 个字符 / enter a name (max. 80 characters)");
            }
            if (item.category() == null) {
                throw invalid(label + "：请选择项目类别 / select a category");
            }
            validateNumber(item.weight(), label + " 权重 / weight", false, 2);
            if (item.score() != null) {
                validateNumber(item.score(), label + " 分数 / score", true, 2);
            }
            if (!names.add(name.toLowerCase(Locale.ROOT))) {
                throw invalid("项目名称不能重复：" + name + " / Duplicate assessment name: " + name);
            }
            if (item.category() == Category.FINAL_EXAM && ++finalExams > 1) {
                throw invalid("Final Exam 只能添加一次 / Only one Final Exam is allowed");
            }

            plannedWeight = plannedWeight.add(item.weight());
            if (item.score() != null) {
                weightedScore = weightedScore.add(item.score().multiply(item.weight()));
                completedWeight = completedWeight.add(item.weight());
                completedCount++;
            }
            cleanItems.add(new Assessment(name, item.category(), item.weight(), item.score()));
        }

        if (plannedWeight.compareTo(ONE_HUNDRED) > 0) {
            throw invalid("权重合计 " + plannedWeight.stripTrailingZeros().toPlainString()
                    + "%，不能超过 100% / Total weight cannot exceed 100%");
        }
        if (completedCount == 0) {
            throw invalid("请至少为一个项目填写已完成分数；未考项目请留空 / Enter at least one completed score");
        }

        BigDecimal remainingWeight = ONE_HUNDRED.subtract(completedWeight);
        BigDecimal unassignedWeight = ONE_HUNDRED.subtract(plannedWeight);
        BigDecimal currentGrade = weightedScore.divide(completedWeight, MATH_CONTEXT);
        BigDecimal maximumPossible = weightedScore.add(remainingWeight.multiply(ONE_HUNDRED))
                .divide(ONE_HUNDRED, MATH_CONTEXT);
        BigDecimal required = null;
        TargetStatus targetStatus;
        String targetMessage;

        if (remainingWeight.compareTo(ZERO) == 0) {
            BigDecimal finalGrade = weightedScore.divide(ONE_HUNDRED, MATH_CONTEXT);
            targetStatus = finalGrade.compareTo(target) >= 0
                    ? TargetStatus.ALREADY_REACHED : TargetStatus.NOT_POSSIBLE;
            targetMessage = targetStatus == TargetStatus.ALREADY_REACHED
                    ? "所有项目已完成，你已达到目标。 / All assessments are complete; target reached."
                    : "所有项目已完成，最终成绩低于目标。 / All assessments are complete; the final grade is below target.";
        } else {
            required = target.multiply(ONE_HUNDRED).subtract(weightedScore)
                    .divide(remainingWeight, MATH_CONTEXT);
            if (required.compareTo(ZERO) <= 0) {
                targetStatus = TargetStatus.ALREADY_REACHED;
                targetMessage = "即使剩余项目得 0 分，你也能达到目标。 / Target secured even with 0 on remaining work.";
            } else if (required.compareTo(ONE_HUNDRED) > 0) {
                targetStatus = TargetStatus.NOT_POSSIBLE;
                targetMessage = "即使剩余项目全部得 100 分，也无法达到该目标。 / Target is not mathematically reachable.";
            } else {
                targetStatus = TargetStatus.ON_TRACK;
                targetMessage = unassignedWeight.compareTo(ZERO) > 0
                        ? "剩余已规划权重为 " + remainingWeight.stripTrailingZeros().toPlainString()
                        + "%，另有 " + unassignedWeight.stripTrailingZeros().toPlainString()
                        + "% 未分配；两者都需达到所列平均分。 / This average applies to all remaining course weight, including unassigned weight."
                        : "剩余项目需要达到的加权平均分。 / Required weighted average on remaining work.";
            }
        }

        return new Result(subject, round(target), round(currentGrade), level(currentGrade),
                round(completedWeight), round(plannedWeight), round(unassignedWeight),
                round(remainingWeight), round(maximumPossible), required == null ? null : round(required),
                targetStatus, targetMessage, completedCount, cleanItems.size());
    }

    private static void validateNumber(BigDecimal value, String label, boolean allowZero, int maxScale) {
        if (value == null) {
            throw invalid(label + " 不能为空 / is required");
        }
        boolean invalidRange = allowZero
                ? value.compareTo(ZERO) < 0 || value.compareTo(ONE_HUNDRED) > 0
                : value.compareTo(ZERO) <= 0 || value.compareTo(ONE_HUNDRED) > 0;
        if (invalidRange) {
            throw invalid(label + (allowZero
                    ? " 必须在 0–100 之间 / must be between 0 and 100"
                    : " 必须大于 0 且不超过 100 / must be greater than 0 and at most 100"));
        }
        if (value.stripTrailingZeros().scale() > maxScale) {
            throw invalid(label + " 最多保留 " + maxScale + " 位小数 / supports at most "
                    + maxScale + " decimal places");
        }
    }

    private static String level(BigDecimal grade) {
        if (grade.compareTo(new BigDecimal("80")) >= 0) return "4";
        if (grade.compareTo(new BigDecimal("70")) >= 0) return "3";
        if (grade.compareTo(new BigDecimal("60")) >= 0) return "2";
        if (grade.compareTo(new BigDecimal("50")) >= 0) return "1";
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

    public enum Category {
        QUIZ, ASSIGNMENT, PROJECT, TEST, FINAL_EXAM
    }

    public enum TargetStatus {
        ON_TRACK, ALREADY_REACHED, NOT_POSSIBLE
    }

    public record Result(String subject, BigDecimal target, BigDecimal currentGrade, String level,
                         BigDecimal completedWeight, BigDecimal plannedWeight, BigDecimal unassignedWeight,
                         BigDecimal remainingWeight, BigDecimal maximumPossible,
                         BigDecimal requiredRemainingAverage, TargetStatus targetStatus,
                         String targetMessage, int completedCount, int assessmentCount) {
    }
}
