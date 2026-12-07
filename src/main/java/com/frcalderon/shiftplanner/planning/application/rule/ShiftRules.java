package com.frcalderon.shiftplanner.planning.application.rule;

import org.springframework.stereotype.Component;

import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;

@Component
public class ShiftRules {

	public void check(WeeklyAssignment assignment, Shift candidate) {
		// TODO(#15): solape con otros turnos del empleado; en edición excluir el propio turno (candidate.id()); en alta es null
		// TODO(#16): dentro del horario de la tienda
		// TODO(#22): semana bloqueada
	}

}
