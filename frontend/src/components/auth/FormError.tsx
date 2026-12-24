import React from 'react';

interface FormErrorProps {
  message: string | null;
}

/**
 * Error line above a form's submit button.
 *
 * `role="alert"` makes a screen reader announce it as soon as it appears —
 * without it, a sighted user sees the failure and a screen-reader user does
 * not, because nothing about submitting moves the focus.
 */
const FormError: React.FC<FormErrorProps> = ({ message }) => {
  if (!message) return null;

  return (
    <p
      role="alert"
      className="text-sm font-body rounded-md border border-f1-red/50 bg-f1-red/10 text-red-200 px-3 py-2"
    >
      {message}
    </p>
  );
};

export default FormError;
