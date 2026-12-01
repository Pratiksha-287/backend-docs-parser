import React from 'react';

const CustomerRow = ({ customer, onSelect }) => (
	<li onClick={onSelect}>{customer.name}</li>
);

export default React.memo(CustomerRow);
