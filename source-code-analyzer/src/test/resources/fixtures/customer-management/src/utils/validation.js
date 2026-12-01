export function validateForm(data) {
	const errors = {};

	if (!data.name) {
		errors.name = 'Name is required';
	}

	if (data.email && !data.email.includes('@')) {
		errors.email = 'Invalid email';
	}

	return errors;
}

export const isEmpty = (obj) => Object.keys(obj).length === 0;
