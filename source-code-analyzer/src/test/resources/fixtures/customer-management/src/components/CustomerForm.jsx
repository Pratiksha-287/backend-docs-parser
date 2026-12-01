import React, { useState } from 'react';
import { validateForm } from '../utils/validation';
import { createCustomer } from '../services/CustomerService';
import { useCustomerContext } from '../context/CustomerContext';

export default function CustomerForm() {
	const [form, setForm] = useState({ name: '', email: '' });
	const [errors, setErrors] = useState({});
	const [submitting, setSubmitting] = useState(false);
	const [done, setDone] = useState(false);
	const { selected } = useCustomerContext();

	const handleChange = (event) => {
		const { name, value } = event.target;

		setForm((previous) => ({ ...previous, [name]: value }));
	};

	const handleSubmit = async (event) => {
		event.preventDefault();

		const validation = validateForm(form);

		if (Object.keys(validation).length > 0) {
			setErrors(validation);

			return;
		}

		setSubmitting(true);

		try {
			await createCustomer(form);

			setDone(true);
		}
		catch (error) {
			setErrors({ submit: error.message });
		}
		finally {
			setSubmitting(false);
		}
	};

	return (
		<form onSubmit={handleSubmit}>
			<input name="name" value={form.name} onChange={handleChange} />
			<input name="email" value={form.email} onChange={handleChange} />
			{selected && <p>Editing {selected.name}</p>}
			<button disabled={submitting}>Save</button>
			{done ? <span>Saved</span> : null}
		</form>
	);
}
