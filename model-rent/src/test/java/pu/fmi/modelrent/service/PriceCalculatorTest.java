package pu.fmi.modelrent.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import pu.fmi.modelrent.exception.ModelRentException;
import pu.fmi.modelrent.model.AiModel;
import pu.fmi.modelrent.model.enums.ModelSize;
import pu.fmi.modelrent.model.enums.Role;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

public class PriceCalculatorTest {

    private AiModel model;
    private PriceCalculator priceCalculator;

    @BeforeEach
    void setUp(){
        model = new AiModel(
                "trakia-medium-1",
                    ModelSize.MEDIUM,
                    new BigDecimal("0.40")
        );

        priceCalculator = new PriceCalculator();
    }

    @Test
    void testThatPartnerHaveNoDiscount(){
        BigDecimal calculatedPrice =
                priceCalculator.calculate(
                        model,
                        10_000,
                        Role.PARTNER
                );

        assertEquals(4.00, calculatedPrice.doubleValue());
    }

    @Test
    void testThatStudentsHaveDiscount(){
        BigDecimal calculatedPrice =
                priceCalculator.calculate(
                        model,
                        10_000,
                        Role.STUDENT
                );

        BigDecimal expectedPrice = new BigDecimal("2.00");

        assertEquals(0, expectedPrice.compareTo(calculatedPrice));
    }

    @Test
    void testThatTeacherHaveDiscount(){
        BigDecimal calculatedPrice =
                priceCalculator.calculate(
                        model,
                        10_000,
                        Role.TEACHER
                );

        BigDecimal expectedPrice = new BigDecimal("3.20");

        assertEquals(0, expectedPrice.compareTo(calculatedPrice));
    }

    @Test
    void testThatPhdHaveDiscount(){
        BigDecimal calculatedPrice =
                priceCalculator.calculate(
                        model,
                        10_000,
                        Role.PHD
                );

        BigDecimal expectedPrice = new BigDecimal("2.80");

        assertEquals(0, expectedPrice.compareTo(calculatedPrice));
    }

    @Test
    @DisplayName("Тестваме, че хвърля грешка, ако модела е null")
    void testThatAiModelIsRequired(){

        ModelRentException exception = assertThrows(ModelRentException.class,
                () -> priceCalculator.calculate(
                null,
                10_000,
                Role.PHD)
        );

        assertEquals("Model is required", exception.getMessage());
    }

    @Test
    @DisplayName("Throws exception if role is null.")
    void testThatRoleIsRequired() {

        ModelRentException exception = assertThrowsExactly(ModelRentException.class,
                () -> priceCalculator.calculate(
                        model,
                        10000,
                        null
                )
        );

        assertEquals("Role is required", exception.getMessage());
    }

    @ParameterizedTest
    @CsvSource({
            "STUDENT, 2_000_000, 360",
            "STUDENT, 500_000_000, 90000",
            "PARTNER, 1_000_000, 400",
            "PARTNER, 1_000_001, 360",
            "PHD, 5_000_000, 1260",
            "PHD, 2, 0",
            "TEACHER, 10_000_000_000, 2880000"
    })
    void testThatDifferentRolesHaveDiscount(Role role, long tokens, String expectedPrice) {
        BigDecimal price = priceCalculator.calculate(model, tokens, role);
        assertEquals(0,new BigDecimal(expectedPrice).compareTo(price));
    }
}
